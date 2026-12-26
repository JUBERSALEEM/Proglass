package proglass.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Crash-safe file engine for the single-document JSON store (Phase 1 —
 * audit DA-01/DA-02, RB-09).
 *
 * Layout inside the app's filesDir:
 *  - `<baseName>`         the live store document (e.g. `proglass-store.json`)
 *  - `<stem>.bak.json`    last-known-good copy of the previous live document
 *  - `<name>.corrupt-<ts>.json`  quarantined corrupt files (never deleted,
 *                         never silently overwritten — preserved for recovery)
 *  - `*.tmp`              in-flight writes; leftovers from interrupted writes
 *                         are cleaned up on load and never read as data
 *
 * Guarantees:
 *  - **Serialised writes.** All saves run under one [Mutex]; the payload
 *    builder is invoked *inside* the lock, so the bytes written always come
 *    from the newest state and concurrent saves can neither interleave nor
 *    let an older snapshot overwrite a newer one (DA-02).
 *  - **Atomic replacement.** New content is written to a tmp file, flushed
 *    and `fsync`ed, then renamed over the target (RB-09). A crash or power
 *    loss mid-write leaves either the old or the new document — never a
 *    torn one — and the previous document is first copied to the backup.
 *  - **Recovery before amnesia.** Loading tries the live file, then the
 *    backup (restoring the live file from it). Only when both are unreadable
 *    are they quarantined and an empty outcome returned for the caller to
 *    seed fresh — with the corrupt evidence preserved on disk (DA-01).
 *
 * This class is deliberately free of Android APIs (pure `java.io` +
 * coroutines) and format-agnostic: callers supply parse/serialise functions.
 * That keeps the corruption/concurrency behaviour unit-testable on the JVM.
 */
class StoreFile(
    private val dir: File,
    private val baseName: String = "proglass-store.json",
) {
    /** The live store document. */
    val file: File get() = File(dir, baseName)

    /** Last-known-good copy of the previous live document. */
    val backupFile: File get() = File(dir, backupName)

    private val backupName: String get() = baseName.removeSuffix(".json") + ".bak.json"

    private val mutex = Mutex()

    /**
     * Atomic replacement operation (tmp -> target, same directory/filesystem).
     * [Files.move] with [StandardCopyOption.ATOMIC_MOVE] is available since
     * API 26 — exactly the app's minSdk — and both files live in the same
     * directory, so the move is a single atomic rename on the internal
     * filesystem. Internal seam so regression tests can simulate replacement
     * failure. Any failure propagates to the caller (see [writeAtomically]):
     * there is deliberately **no** non-atomic copy fallback.
     */
    internal var atomicMove: (File, File) -> Unit = { tmp, target ->
        Files.move(
            tmp.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    }

    sealed interface LoadOutcome<out T> {
        /** [value] parsed successfully; [fromBackup] marks backup recovery. */
        data class Loaded<T>(
            val value: T,
            val fromBackup: Boolean,
            val quarantined: List<File>,
        ) : LoadOutcome<T>

        /** No usable data: first run, or every copy corrupt (and quarantined). */
        data class Empty(val quarantined: List<File>) : LoadOutcome<Nothing>
    }

    /**
     * Loads and parses the store document via [parse] (which must throw on
     * invalid content). Corrupt live files are quarantined — preserved with
     * a `.corrupt-<timestamp>` name — and the backup is tried next; a good
     * backup is restored into the live file before returning
     * [LoadOutcome.Loaded] with `fromBackup = true`. If nothing parses, all
     * corrupt copies are quarantined and [LoadOutcome.Empty] is returned.
     */
    suspend fun <T> load(parse: (String) -> T): LoadOutcome<T> {
        cleanupStaleTmps()
        val quarantined = mutableListOf<File>()

        readTextOrNull(file)?.let { text ->
            try {
                return LoadOutcome.Loaded(parse(text), fromBackup = false, quarantined = quarantined)
            } catch (e: Exception) {
                // Live file unreadable — fall through to the backup copy.
            }
        }

        readTextOrNull(backupFile)?.let { text ->
            // Only the parse is guarded: if the backup itself is unusable we
            // fall through to quarantine + Empty below. Quarantine/restore
            // failures must never cascade into discarding a good backup.
            val result = runCatching { parse(text) }
            if (result.isSuccess) {
                val parsed = result.getOrThrow()
                if (file.exists()) quarantined += quarantine(file)
                // Best-effort restore of the live file; if it fails the
                // backup (and the parsed value) are still safe.
                runCatching {
                    mutex.withLock {
                        writeAtomically(file, text.toByteArray(Charsets.UTF_8))
                    }
                }
                return LoadOutcome.Loaded(parsed, fromBackup = true, quarantined = quarantined)
            }
        }

        if (file.exists()) quarantined += quarantine(file)
        if (backupFile.exists()) quarantined += quarantine(backupFile)
        return LoadOutcome.Empty(quarantined)
    }

    /**
     * Serialises (via [build], invoked under the write lock so it captures
     * the newest state), backs up the current live document, then atomically
     * replaces the live document. Throws on I/O failure after cleaning up
     * the tmp file; the previous live document (and backup) remain intact.
     */
    suspend fun saveAtomically(build: () -> String) {
        mutex.withLock {
            val bytes = build().toByteArray(Charsets.UTF_8)
            if (file.exists() && file.length() > 0) {
                writeAtomically(backupFile, file.readBytes())
            }
            writeAtomically(file, bytes)
        }
    }

    /**
     * Writes [bytes] to [target] via tmp-file + fsync + atomic rename
     * ([atomicMove]). On any failure — including filesystems that cannot
     * honour ATOMIC_MOVE — the tmp file is removed, the exception
     * propagates (the save has failed; it is never silently "completed"
     * by a non-atomic copy), and [target] is left untouched, so the
     * previous document and its last-known-good backup remain intact.
     */
    private fun writeAtomically(target: File, bytes: ByteArray) {
        val tmp = File(dir, target.name + ".tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.channel.force(true)
            }
            atomicMove(tmp, target)
            syncDir()
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            throw e
        }
    }

    /**
     * Moves a corrupt [f] aside to `<stem>.corrupt-<timestamp>.json` and
     * returns the quarantine file (or [f] itself if it could not be moved).
     * The content is preserved byte-for-byte for manual recovery.
     */
    private fun quarantine(f: File): File {
        val stem = f.name.removeSuffix(".json")
        val stamp = System.currentTimeMillis()
        var target = File(dir, "$stem.corrupt-$stamp.json")
        var suffix = 1
        while (target.exists()) {
            target = File(dir, "$stem.corrupt-$stamp-$suffix.json")
            suffix++
        }
        val moved = runCatching { f.renameTo(target) }.getOrDefault(false) ||
            runCatching {
                f.copyTo(target, overwrite = false)
                f.delete()
            }.isSuccess
        syncDir()
        return if (moved) target else f
    }

    /** Removes tmp files left behind by interrupted writes (never data). */
    private fun cleanupStaleTmps() {
        // Includes the pre-Phase-1 tmp name for upgrades from older builds.
        val names = listOf(file.name + ".tmp", backupFile.name + ".tmp", "proglass-store.tmp")
        names.forEach { runCatching { File(dir, it).delete() } }
    }

    private fun readTextOrNull(f: File): String? =
        runCatching { if (f.exists()) f.readText(Charsets.UTF_8) else null }.getOrNull()

    /** Best-effort directory fsync so renames survive power loss (RB-09). */
    private fun syncDir() {
        // RandomAccessFile read-only on a directory is the portable way to
        // fsync the directory itself (FileOutputStream refuses directories).
        runCatching { java.io.RandomAccessFile(dir, "r").use { it.channel.force(true) } }
    }
}
