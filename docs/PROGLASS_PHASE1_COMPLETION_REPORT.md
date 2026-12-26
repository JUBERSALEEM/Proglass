# ProGlass — Phase 1 Completion Report (Business Data Protection)

**Phase:** 1 of 8 · **Findings in scope:** DA-01 (CRITICAL), DA-02 (HIGH), RB-09
**Roadmap:** `docs/PROGLASS_MASTER_ENGINEERING_ROADMAP.md` · **Audit:** `docs/PROGLASS_PHASE0_FULL_AUDIT.md`

## Status — read this first

| Aspect | State |
|---|---|
| Code change | **IMPLEMENTED** (commit `eb53ea2`) |
| Compile verification | **DONE** — CI `assembleDebug` SUCCESS (run 51987883467) |
| Unit-test execution | **NOT DONE** — 12 tests written, **0 executed** (no JDK in sandbox; CI workflow runs no tests). Not compile-verified either: `assembleDebug` does not compile test sources |
| User approval of result | **PENDING** — execution was user-approved; the outcome now awaits user review |
| Phase 2 | **NOT STARTED** — awaits explicit user approval |

Per roadmap evidence rules: IMPLEMENTED ≠ VERIFIED ≠ APPROVED. DA-01/DA-02/RB-09 are
therefore **not closed**; they remain in the tracker as "fix implemented, verification
pending" until the regression tests are actually executed (dev machine run, or Phase 6
CI wiring).

## SHAs

- **Starting HEAD:** `1625027` ([bot] dist APK, CI run 23) — worktree clean except untracked root APK + Phase 0 docs.
- **Code commit:** `eb53ea2` — "Phase 1: crash-safe business-data store (DA-01/DA-02, RB-09)".
- **Bot APK commit:** `01a9325` ([bot] dist APK, run 24, from CI run 51987883467).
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
- **Executed: NONE.** This sandbox has no JDK/Android SDK (`java`/`javac`/`kotlinc`
  absent, `ANDROID_HOME` unset — re-verified before editing), and the CI workflow runs
  `assembleDebug` only. The 11 pre-existing tests were likewise never executed (Phase 0
  baseline: statically traced, 10 likely-pass / 1 likely-pass). **Nothing in this report
  claims a test pass.** First execution: `./gradlew testDebugUnitTest` on a dev machine,
  or after Phase 6 wires tests into CI.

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

1. **Regression tests unexecuted and not compile-verified** (see above) — the top residual risk.
2. `loadWarning` is not yet surfaced in UI (diagnostic-only; a later phase owns UX). Users
   currently recover silently-but-safely.
3. Backup restore during load is best-effort: if the restore write fails, data still loads
   from backup in memory and the backup file stays intact (self-heals on next save).
4. Directory fsync is best-effort (some filesystems ignore it) — file-content fsync + backup
   rotation carry the guarantee.
5. Intentionally **not** touched (out of Phase 1 scope, preserved for their phases):
   qty-0 resurrection `Store.kt:627` (DA-03/Phase 2), stocks-empty reseeding (DA-15/Phase 2),
   schema-version read/validation (DA-31/Phase 2), permissive `opt*` parsing semantics.
6. Quarantined `.corrupt-*.json` files accumulate in `filesDir` by design (evidence
   preservation); a future phase may add user-facing recovery/export of them.

## Approval status

- Execution of Phase 1: **APPROVED by user** (instruction to implement DA-01/DA-02 only,
  then STOP).
- Phase 1 result: **awaiting user approval**. Status until then: IMPLEMENTED, not VERIFIED.
- **Phases 2–8 remain NOT STARTED and pending.** No Phase 2 work has begun.
