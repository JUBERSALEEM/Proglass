package proglass

import proglass.core.StoreFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase 1 regression tests for the crash-safe store engine
 * (audit DA-01 corrupt-store recovery, DA-02 concurrent-save race,
 * RB-09 interrupted-write/fsync durability).
 *
 * NOTE: these tests are written but have NOT been executed yet — the
 * authoring sandbox has no JDK/Android SDK. First execution must happen
 * via `./gradlew testDebugUnitTest` (dev machine or Phase 6 CI wiring);
 * see docs/PROGLASS_PHASE1_COMPLETION_REPORT.md.
 */
class StoreFileTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var store: StoreFile

    @Before
    fun setUp() {
        dir = tmp.newFolder()
        store = StoreFile(dir)
    }

    /** Identity parser that rejects corrupt/empty content (like JSONObject). */
    private val parse: (String) -> String = { text ->
        if (text.isEmpty() || text == CORRUPT) throw IllegalStateException("corrupt document") else text
    }

    @Test
    fun firstRunIsEmpty() = runBlocking {
        val outcome = store.load(parse)
        assertTrue(outcome is StoreFile.LoadOutcome.Empty)
        assertTrue((outcome as StoreFile.LoadOutcome.Empty).quarantined.isEmpty())
        assertFalse(store.file.exists())
    }

    @Test
    fun saveThenLoadRoundTrips() = runBlocking {
        store.saveAtomically { "v1" }
        val outcome = store.load(parse)
        val loaded = outcome as StoreFile.LoadOutcome.Loaded
        assertEquals("v1", loaded.value)
        assertFalse(loaded.fromBackup)
        assertTrue(loaded.quarantined.isEmpty())
    }

    @Test
    fun saveRotatesPreviousDocumentIntoBackup() = runBlocking {
        store.saveAtomically { "v1" }
        store.saveAtomically { "v2" }
        assertEquals("v2", store.file.readText())
        assertEquals("v1", store.backupFile.readText())
    }

    @Test
    fun corruptLiveFileRecoversFromBackupAndQuarantinesOriginal() = runBlocking {
        store.saveAtomically { "v1" }
        store.saveAtomically { "v2" } // live=v2, backup=v1
        store.file.writeText(CORRUPT)

        val loaded = store.load(parse) as StoreFile.LoadOutcome.Loaded
        assertEquals("v1", loaded.value)
        assertTrue(loaded.fromBackup)
        assertEquals(1, loaded.quarantined.size)
        // Corrupt evidence preserved byte-for-byte, never silently destroyed.
        assertEquals(CORRUPT, loaded.quarantined.single().readText())
        assertTrue(loaded.quarantined.single().name.contains(".corrupt-"))
        // Live file restored from the backup.
        assertEquals("v1", store.file.readText())
    }

    @Test
    fun bothCopiesCorruptAreQuarantinedAndOutcomeIsEmpty() = runBlocking {
        store.saveAtomically { "v1" }
        store.saveAtomically { "v2" }
        store.file.writeText(CORRUPT)
        store.backupFile.writeText(CORRUPT)

        val outcome = store.load(parse)
        assertTrue(outcome is StoreFile.LoadOutcome.Empty)
        val quarantined = (outcome as StoreFile.LoadOutcome.Empty).quarantined
        assertEquals(2, quarantined.size)
        quarantined.forEach { assertEquals(CORRUPT, it.readText()) }
        assertFalse(store.file.exists())
        assertFalse(store.backupFile.exists())
    }

    @Test
    fun corruptLiveFileWithoutBackupDoesNotCrash() = runBlocking {
        store.file.writeText(CORRUPT)

        val outcome = store.load(parse)
        assertTrue(outcome is StoreFile.LoadOutcome.Empty)
        val quarantined = (outcome as StoreFile.LoadOutcome.Empty).quarantined
        assertEquals(1, quarantined.size)
        assertEquals(CORRUPT, quarantined.single().readText())
    }

    @Test
    fun emptyLiveFileFallsBackToBackup() = runBlocking {
        // Legacy power-loss artefact: zero-byte live file.
        store.saveAtomically { "v1" }
        store.saveAtomically { "v2" }
        store.file.writeText("")

        val loaded = store.load(parse) as StoreFile.LoadOutcome.Loaded
        assertEquals("v1", loaded.value)
        assertTrue(loaded.fromBackup)
    }

    @Test
    fun structuralParseFailureAlsoFallsBackToBackup() = runBlocking {
        // Simulates applyRoot() rejecting a syntactically valid but
        // structurally unusable document (the AppStore trial-parse path).
        val strict: (String) -> String = { text ->
            if (text == "BAD-SHAPE") throw IllegalArgumentException("bad shape") else text
        }
        store.saveAtomically { "GOOD" }
        store.saveAtomically { "BAD-SHAPE" }

        val loaded = store.load(strict) as StoreFile.LoadOutcome.Loaded
        assertEquals("GOOD", loaded.value)
        assertTrue(loaded.fromBackup)
    }

    @Test
    fun legacyStoreFileLoadsUnchangedAndStaleTmpIsCleaned() = runBlocking {
        // A pre-Phase-1 store file (no backup, old tmp name present).
        store.file.writeText("""{"version":1,"currency":"AED"}""")
        File(dir, "proglass-store.tmp").writeText("PARTIAL-WRITE")

        val loaded = store.load(parse) as StoreFile.LoadOutcome.Loaded
        assertEquals("""{"version":1,"currency":"AED"}""", loaded.value)
        assertFalse(loaded.fromBackup)
        assertFalse(File(dir, "proglass-store.tmp").exists())
    }

    @Test
    fun interruptedWriteTmpIsIgnoredAndCleanedOnLoad() = runBlocking {
        store.saveAtomically { "v1" }
        File(dir, "proglass-store.json.tmp").writeText("HALF-WRITTEN")

        val loaded = store.load(parse) as StoreFile.LoadOutcome.Loaded
        assertEquals("v1", loaded.value)
        assertFalse(File(dir, "proglass-store.json.tmp").exists())
    }

    @Test
    fun failedSaveLeavesLastKnownGoodIntact() = runBlocking {
        store.saveAtomically { "v1" }
        store.saveAtomically { "v2" }

        val failed = runCatching {
            store.saveAtomically { throw IllegalStateException("serialisation failed") }
        }
        assertTrue(failed.isFailure)
        assertEquals("v2", store.file.readText())
        assertEquals("v1", store.backupFile.readText())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun concurrentSavesAreSerialisedAndNewestStateWins() = runBlocking {
        val counter = AtomicInteger(0)
        val latest = AtomicInteger(0)
        val jobs = (1..50).map {
            async(Dispatchers.Default) {
                val seq = counter.incrementAndGet()
                latest.set(seq)
                // Payload built inside the lock reads the newest state,
                // exactly like AppStore.persistLocked (DA-02 regression).
                store.saveAtomically { latest.get().toString() }
            }
        }
        jobs.awaitAll()

        // No torn content, no lost update: the final save built its payload
        // from the newest state, so the file content equals the last value
        // any coroutine published (which setter lands last is scheduling-
        // dependent, hence compare against `latest`, not a constant).
        val content = store.file.readText()
        assertTrue(content.matches(Regex("\\d+")))
        assertEquals(latest.get().toString(), content)
        val loaded = store.load(parse) as StoreFile.LoadOutcome.Loaded
        assertEquals(content, loaded.value)
    }

    @Test
    fun liveReplacementFailurePreservesLastValidCopyAndFails() = runBlocking {
        store.saveAtomically { "v1" }
        store.saveAtomically { "v2" } // live=v2, backup=v1

        // Backup rotation succeeds; only the live-file atomic replacement fails.
        store.atomicMove = { tmp, target ->
            if (target == store.file) throw IOException("simulated replacement failure")
            Files.move(
                tmp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        }
        val failed = runCatching { store.saveAtomically { "v3" } }

        // The save reports failure (no silent non-atomic fallback)...
        assertTrue(failed.isFailure)
        // ...the previous valid document is untouched...
        assertEquals("v2", store.file.readText())
        // ...(rotated to backup before the failed replacement)...
        assertEquals("v2", store.backupFile.readText())
        // ...no tmp debris remains...
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        // ...and the last-known-good data still loads.
        val loaded = store.load(parse) as StoreFile.LoadOutcome.Loaded
        assertEquals("v2", loaded.value)
    }

    @Test
    fun unsupportedAtomicMoveFailsSafelyWithoutTouchingLiveFile() = runBlocking {
        store.saveAtomically { "v1" }

        store.atomicMove = { _, _ ->
            throw AtomicMoveNotSupportedException(null, null, "simulated unsupported")
        }
        val failed = runCatching { store.saveAtomically { "v2" } }

        assertTrue(failed.isFailure)
        assertEquals("v1", store.file.readText())
        assertFalse(store.backupFile.exists())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    private companion object {
        const val CORRUPT = "CORRUPT"
    }
}
