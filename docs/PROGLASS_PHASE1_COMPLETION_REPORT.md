# ProGlass — Phase 1 Completion Report (Business Data Protection)

**Phase:** 1 of 8 · **Findings in scope:** DA-01 (CRITICAL), DA-02 (HIGH), RB-09
**Roadmap:** `docs/PROGLASS_MASTER_ENGINEERING_ROADMAP.md` · **Audit:** `docs/PROGLASS_PHASE0_FULL_AUDIT.md`

## Status — read this first

| Aspect | State |
|---|---|
| Code change | **IMPLEMENTED** (`eb53ea2`) + **verification corrections** (`5b6ceba`, see below) |
| Compile verification | **DONE** — CI `assembleDebug` SUCCESS (runs 51987883467, 51989416824, 51989712212-build-step) |
| Unit-test execution | **DONE** — CI `testDebugUnitTest`: **25 tests, 0 failures, 0 errors, 0 skipped** (run 51990130958; also green on 51989416925 / 51989712228 / 51989920317) |
| User approval of result | **PENDING** — corrections execution was user-directed; the outcome now awaits user review |
| Phase 2 | **NOT STARTED** — awaits explicit user approval |

Per roadmap evidence rules: IMPLEMENTED ≠ VERIFIED ≠ APPROVED. With the corrections,
DA-01/DA-02/RB-09 are **VERIFIED** (fix implemented + regression tests actually executed
green in CI) but **not APPROVED** — approval is the user's. Physical-device behaviour
remains unverified and is reported separately (Rule 7).

## SHAs

- **Starting HEAD:** `1625027` ([bot] dist APK, CI run 23) — worktree clean except untracked root APK + Phase 0 docs.
- **Code commit:** `eb53ea2` — "Phase 1: crash-safe business-data store (DA-01/DA-02, RB-09)".
- **Bot APK commit:** `01a9325` ([bot] dist APK, run 24, from CI run 51987883467).
- **Corrections commits:** `5b6ceba` (warnings + atomic-only + tests + CI workflow),
  `1408201` ([bot] APK run 25), `69dbfe3` / `732d2d9` / `3ee8a51` (CI evidence plumbing).
- **This report:** lands in the following docs commit on `arena/a1b6aacc-proglass`
  (verify with `git log --follow -- docs/PROGLASS_PHASE1_COMPLETION_REPORT.md`).
- Branch throughout: `arena/a1b6aacc-proglass` (origin `JUBERSALEEM/Proglass`). No history rewrites, no force-push.

## Files changed (code commit eb53ea2)

| File | Change |
|---|---|
| `app/src/main/java/proglass/core/StoreFile.kt` | **NEW** (182 lines) — crash-safe file engine, pure `java.io` + coroutines |
| `app/src/main/java/proglass/core/Store.kt` | Modified (+86/−30): delegates all file I/O to `StoreFile`; `load()` rewritten (recover-then-quarantine); `persistLocked()` serialised; JSON build extracted to `buildRoot()`; `loadWarning` added |
| `app/src/test/java/proglass/StoreFileTest.kt` | **NEW** (12 tests) — DA-01/DA-02/RB-09 regression suite |
| `docs/PROGLASS_MASTER_ENGINEERING_ROADMAP.md` | **NEW** — permanent 8-phase roadmap + DA/RB tracker |
| `docs/PROGLASS_PHASE0_FULL_AUDIT.md`, `PROGLASS_PHASE0_TEST_BASELINE.md`, `PROGLASS_PHASE0_PLAY_STORE_GAP_ANALYSIS.md` | Committed (created in Phase 0) |

No other production files touched. Parsing/serialisation/migrations in `Store.kt`
(`applyRoot` body = the former `load()` body verbatim; all `parse*`/`*Json` helpers
unchanged), `Calc.kt`, `Files.kt`, optimizer, UI, Gradle, manifest: **untouched**.
No destructive migration or reset anywhere.

## Findings and how the fix addresses them

### DA-01 (CRITICAL) — corrupt store silently wiped all business data
Before: any parse failure → `seedDefaults()` overwrote the only copy of the data.
Now (`StoreFile.load` + `AppStore.load`):
- Live file parsed (trial-apply: JSON **and** structural failures both count).
- On failure, the last-known-good backup (`proglass-store.bak.json`, rotated on every
  save) is parsed; the corrupt live file is **quarantined** to
  `proglass-store.corrupt-<timestamp>.json` (bytes preserved) and the live file is
  restored from the backup.
- Only if both copies fail are both quarantined and a fresh store seeded — with the
  corrupt evidence still on disk and `loadWarning` set (UI surfacing is a later phase).
- Stale tmp files (incl. the pre-Phase-1 `proglass-store.tmp`) are deleted unread.

### DA-02 (HIGH) — concurrent persists raced on one shared tmp file
Before: unlocked `persistLocked()`; concurrent saves could interleave on the tmp file
(torn output) or a stale snapshot could overwrite a newer one.
Now: one `Mutex` serialises all saves **and the payload is built inside the lock**
(`buildRoot()` runs under the mutex), so the newest state always wins and writes can
never interleave.

### RB-09 (RISK) — no fsync before rename; power loss could strand an empty file
Now: tmp file `flush` + `channel.force(true)` before rename; directory fsynced after
rename (best-effort `RandomAccessFile(dir,"r")`). Backup rotation happens before
replacement, so at every instant at least one complete copy exists.

## Tests

- **Written:** `StoreFileTest` — 12 tests: first-run empty; round-trip; backup rotation;
  corrupt-live→backup recovery + quarantine byte-preservation; both-corrupt quarantine;
  corrupt-without-backup; empty-live-file fallback; structural-failure fallback;
  legacy-file loads unchanged + legacy tmp cleanup; interrupted-write tmp ignored/cleaned;
  failed save preserves last-known-good; 50-way concurrent saves (no torn content,
  newest-state-wins).
- **Executed (post-review corrections): ALL 25, ALL PASS.** The sandbox still has no
  JDK, so execution moved to a dedicated CI workflow (`.github/workflows/unit-tests.yml`,
  `testDebugUnitTest` on JDK 17 + SDK 35). Actual JUnit results, run 51990130958
  (annotation + uploaded reports): `CalcTest` 5/5, `OptEngineTest` 6/6,
  `StoreFileTest` 14/14 (12 original + 2 replacement-failure tests) —
  **tests=25 failures=0 errors=0 skipped=0**. The same suite was green on three earlier
  CI runs. (One transparency note: the first totals-annotation run printed `tests=0` due
  to a bug in my awk extractor — quoted values converted to 0; the underlying JUnit XML
  always showed the true 25/0/0/0, and the extractor is fixed and locally verified.)

## Build verification

- GitHub Actions run **51987883467 SUCCESS** on `eb53ea2`: checkout → JDK 17 → SDK 35 →
  `assembleDebug` → artifact → bot-published `dist/ProGlass-debug.apk` (commit `01a9325`).
  This compile-verifies main sources only; it does not execute tests (Rule 5).
- Root `ProGlass-debug.apk` refreshed from `dist/`: 17,253,941 bytes,
  md5 `66eb530183211391504a3cfe0a5604f1` (untracked, as before; not committed).
- No lint, no release/AAB build (unsigned by design at this stage — Phase 6/DA-32).
- No physical-device verification exists (Rule 7) — behaviour on device (notably dir-fsync
  and rename-over semantics on real filesystems) is unverified.

## Unresolved risks / deliberate non-changes

1. ~~Regression tests unexecuted~~ — **resolved by the corrections**: 25/25 executed green
   in CI (see Tests). Residual: no physical-device verification of fsync/rename/dialog
   behaviour (emulator/CI-JVM evidence only).
2. ~~`loadWarning` not surfaced~~ — **resolved by the corrections**: root dialogs now show
   recovery vs fresh-start distinctly, once until acknowledged (see corrections section).
3. Backup restore during load is best-effort: if the restore write fails, data still loads
   from backup in memory and the backup file stays intact (self-heals on next save).
4. Directory fsync is best-effort (some filesystems ignore it) — file-content fsync + backup
   rotation carry the guarantee.
5. Intentionally **not** touched (out of Phase 1 scope, preserved for their phases):
   qty-0 resurrection `Store.kt:627` (DA-03/Phase 2), stocks-empty reseeding (DA-15/Phase 2),
   schema-version read/validation (DA-31/Phase 2), permissive `opt*` parsing semantics.
6. Quarantined `.corrupt-*.json` files accumulate in `filesDir` by design (evidence
   preservation); a future phase may add user-facing recovery/export of them.

## Verification corrections (post-review, 2026-12-26)

Independent review raised two items; both fixed in commit `5b6ceba`, then verified by
actually executing the suite in CI (commits `69dbfe3`, `732d2d9`, `3ee8a51` are CI-harness
evidence plumbing only).

**A. User-visible recovery notification.** `AppStore.loadWarning` is now snapshot state
with `loadWarningRecovered` + `loadWarningAcknowledged`; `MainActivity` root shows one
`AlertDialog` — *"Your data was recovered"* (backup path) or *"Saved data could not be
loaded"* (both-corrupt fresh start) — with plain-language text, no stack traces, until
the user taps "I understand". State-backed, so recompositions never re-show it.
Quarantined files remain preserved on disk.

**B. Atomic replacement only.** `StoreFile.writeAtomically` no longer falls back to a
direct copy: replacement is `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)` (API 26 =
minSdk, same directory ⇒ single atomic rename). If the filesystem cannot honour it, the
save **fails** (tmp removed, exception → `saveError`), live file and last-known-good
backup untouched. `AppStore.persist()` records failures in user-readable `saveError`
(no crash, no stack trace); the Inquiry/Proforma/LPO editors and About preferences gate
their "saved" popups on `saveError == null`, so a failed save is never shown as success.
(The remaining `renameTo`/`copyTo` in `StoreFile` is inside `quarantine()` only — moving
a corrupt file to a fresh unique name for evidence preservation, never overwriting good
data.) New tests: `liveReplacementFailurePreservesLastValidCopyAndFails`,
`unsupportedAtomicMoveFailsSafelyWithoutTouchingLiveFile` (via the internal `atomicMove`
seam).

**C. Test execution.** New `.github/workflows/unit-tests.yml` runs
`testDebugUnitTest` (JDK 17, SDK 35) and uploads JUnit reports; totals are emitted as a
check-run annotation. Actual results (run 51990130958): **tests=25, failures=0, errors=0,
skipped=0** — CalcTest 5, OptEngineTest 6, StoreFileTest 14. Green runs: 51989416925,
51989712228, 51989920317, 51990130958. Build APK run 51989712212: build step SUCCESS;
its bot *publish* step failed because a concurrent push raced the bot's push (the
corrections APK itself had already published as `1408201`) — infrastructure race, not a
code failure; subsequent pushes avoided the publish window.

Updated APK: root `ProGlass-debug.apk` from `dist/` (`1408201`), 17,253,941 bytes,
md5 `0df5c9f20eb2ea8fa89c4ad744eecf4b` (untracked, as before).

## Approval status

- Phase 1 execution + these corrections: **user-directed/approved**.
- Phase 1 result: **VERIFIED** (tests executed green in CI), **approval PENDING** user review.
- **Phases 2–8 remain NOT STARTED and pending.** No Phase 2 work has begun.
