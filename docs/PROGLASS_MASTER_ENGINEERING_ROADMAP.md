# ProGlass — Master Engineering Roadmap (Permanent Source of Truth)

**Repository:** `JUBERSALEEM/Proglass` · **Branch:** `arena/a1b6aacc-proglass`
**App:** native Kotlin/Jetpack Compose Android app (package `com.proglass`).
*Not* to be confused with `ProGlassAutomationADV`, the separate WPF desktop application.

**Audit source of truth (inputs to this roadmap):**
`docs/PROGLASS_PHASE0_FULL_AUDIT.md` (findings DA-01…DA-32, risks RB-01…RB-10) ·
`docs/PROGLASS_PHASE0_TEST_BASELINE.md` · `docs/PROGLASS_PHASE0_PLAY_STORE_GAP_ANALYSIS.md`

## How to use this document — mandatory session protocol

1. **At the beginning of every session, read this roadmap and the latest phase
   completion report before doing any work.** Do not restart the audit or invent a
   new plan; continue from the recorded state.
2. Never discard, silently shorten, or forget pending phases or findings.
3. Update this document in the same commit series as the work it describes
   (status, commits, test evidence). Every phase ends with a dedicated
   `docs/PROGLASS_PHASE<N>_COMPLETION_REPORT.md`.
4. **Never begin the next phase without the user's explicit approval.**

### Tracking rules (binding)

1. `IMPLEMENTED` does not mean `VERIFIED`.
2. `VERIFIED` does not mean `APPROVED`.
3. A test that was not executed must never be reported as passed.
4. A successful compilation does not prove runtime correctness.
5. CI configuration does not prove CI has successfully executed.
6. A release APK/AAB build does not prove Play Store acceptance.
7. Physical-device behaviour is reported separately from emulator/static verification.
8. Never mark a phase complete without its acceptance criteria and supporting evidence.
9. Never silently close, remove, or downgrade an audit finding. A finding leaves the
   tracker only by (a) verified fix, or (b) explicit user acceptance as a documented
   limitation recorded here.
10. Never begin the next phase without explicit user approval.
11. Do not modify future phases' production code during the current phase.
12. Never reset, force-push, or rewrite Git history. Never commit build outputs or credentials.

### Status vocabulary

`NOT STARTED` → `IN PROGRESS` → `IMPLEMENTED` (code+tests written, not yet proven) →
`VERIFIED` (tests/builds actually executed with recorded evidence) →
`APPROVED` (user explicitly approved the phase result). `BLOCKED` when progress
requires something outside the agent's control (e.g. signing credentials, device).

### Environment note (applies until re-verified)

The Arena sandbox has **no JDK and no Android SDK** (`java`/`javac`/`kotlinc` absent,
`ANDROID_HOME` unset — re-verified 2026-12-26). Consequences, recorded honestly in
every phase report: Gradle tasks and unit tests **cannot be executed locally**;
the only executable build verification available is GitHub Actions
(`assembleDebug` on this branch). Unit-test execution must happen via Phase 6 CI
changes or a developer machine. A test that exists but was not run is recorded as
"written, NOT EXECUTED" — never as passed.

---

## Phase status table

| Phase | Name | Audit findings | Status | Commits | Tests required | Tests actually executed | Build verification | Remaining risks | User approval |
|---|---|---|---|---|---|---|---|---|---|
| 1 | Business Data Protection | DA-01, DA-02, RB-09 | **VERIFIED** (not APPROVED) | `eb53ea2`, `5b6ceba` (corrections), bot APKs `01a9325`/`1408201`, CI plumbing `69dbfe3`/`732d2d9`/`3ee8a51` | Corrupt-file, backup-recovery, concurrent-save, failed-write, tmp-cleanup, legacy-compat, last-known-good preservation, replacement-failure | **25 executed, 25 passed** (CalcTest 5, OptEngineTest 6, StoreFileTest 14) — CI `testDebugUnitTest` run **51990130958**: tests=25 failures=0 errors=0 skipped=0 (also green 51989416925/51989712228/51989920317) | CI `assembleDebug` SUCCESS (51987883467, 51989416824; 51989712212 build-step ✓, bot publish raced a concurrent push) | No physical-device verification yet; backup-restore best-effort | Execution + corrections **user-directed**; result approval **PENDING** |
| 2 | Calculation and Input Safety | DA-03, DA-04, DA-14, DA-15, DA-17, DA-28, DA-31 | **VERIFIED** (not APPROVED) | `19db2c3` (code), `50bf577` (bot APK), docs commit follows report | Qty-0 round-trip/import, percent bounds, numbering, stocks-empty, decimal-cap/finite, validation boundaries, overflow/rounding | **59 executed, 59 passed** (25 baseline → +34 new `InputSafetyTest`; failures=0 errors=0 skipped=0, CI run 51991883850) | CI `assembleDebug` SUCCESS run 51991883926; bot `50bf577` | No physical-device verification; org.json paths logic-tested via pure helpers; import qty ceiling = DA-06 (Phase 4); DA-31 currency/status remainder documented | Execution **user-authorised**; result approval **PENDING** |
| 3 | Import/Export Security and Reliability | DA-05, DA-16, DA-18, DA-21, DA-22, RB-03, RB-04, RB-08 | NOT STARTED | — | ZIP-bomb caps, formula cells, CSV injection, PDF pagination, save-result honesty, cache pruning | — | — | — | Not approved |
| 4 | Optimizer and Cut-List Correctness | DA-06, DA-08, DA-09, DA-23, RB-01, RB-02 | NOT STARTED | — | Expanded-piece ceiling, stage=depth, remnant cuts, colour grouping/substitution, conservation/stress | — | — | — | Not approved |
| 5 | Unsaved-Work Protection | DA-10, DA-11, DA-12, DA-13, DA-20, RB-05, RB-06, RB-07 | NOT STARTED | — | Dirty-back prompt, process-death restore, delete confirmations, double-tap guards, lifecycle | — | — | — | Not approved |
| 6 | Android Platform & Play Readiness | DA-07, DA-25, DA-30, DA-32, RB-10 | NOT STARTED | — | Inset layout, API-36 target, signed AAB build, R8/shrink verification, CI tests+lint, manifest/permissions audit | — | — | Signing credentials (user-held) | Not approved |
| 7 | Documentation and Product Consistency | DA-19, DA-24, DA-26, DA-27, DA-29 | NOT STARTED | — | Preview≡PDF golden parity (or claim correction), docs-vs-code reconciliation | — | — | — | Not approved |
| 8 | Expanded Testing and Final Release Qualification | Qualification of all above | NOT STARTED | — | Migration/recovery, calc+optimizer edges, hostile files, lifecycle/devices, full CI + release builds, qualification report separating build-/test-/device-verified | — | — | — | Not approved |

## Finding tracker (DA-01…DA-32, RB-01…RB-10)

Status per finding: `OPEN` until its phase is VERIFIED. Phase 1 may also close RB-09.

| ID | Sev | Phase | Finding (short) | Status |
|---|---|---|---|---|
| DA-01 | CRITICAL | 1 | Corrupt store → silent total wipe, no backup/quarantine/warning | **VERIFIED** (`eb53ea2` backup recovery + quarantine; `5b6ceba` user-visible dialogs) — CI tests executed green; not APPROVED (user review pending); device-unverified |
| DA-02 | HIGH | 1 | Concurrent persists race on shared tmp (torn file / lost update) | **VERIFIED** (`eb53ea2` mutex-serialised saves, payload built in-lock; `5b6ceba` atomic-only replacement + saveError gating) — CI tests executed green; not APPROVED |
| DA-03 | HIGH | 2 | Qty 0 resurrected to 1 on reload (Store.kt:627) and import (Files.kt:381) | **VERIFIED** (`19db2c3`: `qtyOnLoad` preserves 0 in store+import; import skips qty-0 rows counted) — CI tests executed; not APPROVED |
| DA-04 | HIGH | 2 | Discount/tax % unbounded → negative totals (Calc.kt:209-218) | **VERIFIED** (`19db2c3`: 0–100 validation at save for PI+LPO, calc legacy guard, charge validation) — CI tests executed (150% legacy → taxable 0, never negative); not APPROVED |
| DA-05 | HIGH | 3 | XLSX import unbounded ZIP decompression → OOM (Files.kt:201-213) | OPEN |
| DA-06 | HIGH | 4 | Optimizer `expand()` qty unbounded → OOM (Optimizer.kt:519) | OPEN |
| DA-07 | HIGH | 6 | No edge-to-edge inset handling at targetSdk 35 | OPEN |
| DA-08 | HIGH | 4 | Cut-list "stage" cycles 1→2→3, shared across sheets (Optimizer.kt:419) | OPEN |
| DA-09 | MEDIUM | 4 | Remnant sheets duplicate parent cut history (Optimizer.kt:452) | OPEN |
| DA-10 | MEDIUM | 5 | No unsaved-changes guard on Back in any editor | OPEN |
| DA-11 | MEDIUM | 5 | Process death loses all editing (0× rememberSaveable; in-memory nav) | OPEN |
| DA-12 | MEDIUM | 5 | List Delete buttons act instantly, no confirmation (InquiryScreens:169, ProformaScreens:168) | OPEN |
| DA-13 | MEDIUM | 5 | Spec-group removal instantly deletes its lines (InquiryScreens:684) | OPEN |
| DA-14 | MEDIUM | 2 | Duplicate document numbers possible; highest reused after delete | **VERIFIED** (`19db2c3`: persisted `numberSeq` high-water + uniqueness validation/save guard) — CI tests executed (delete-002→next is 003); not APPROVED |
| DA-15 | MEDIUM | 2 | All stocks deleted → defaults resurrect on restart (Store.kt:92) | **VERIFIED** (`19db2c3`: present-empty respected via `stocksOnLoad`; defaults only when key absent) — CI tests executed; not APPROVED |
| DA-16 | MEDIUM | 3 | CSV formula injection via free-text cells (Files.kt:40-51) | OPEN |
| DA-17 | MEDIUM | 2 | Decimal fields uncapped → Infinity → Money.round crash (Common.kt:493, Calc.kt:23) | **VERIFIED** (`19db2c3`: 12-char/single-dot/finite field guards + Money/round3/fmt3 non-finite-safe) — CI tests executed (400-digit paste rejected; ∞ renders 0.00); not APPROVED |
| DA-18 | MEDIUM | 3 | PDF panels clip overflow instead of paginating (Files.kt:877, 951, 617) | OPEN |
| DA-19 | MEDIUM | 7 | Preview ≠ PDF dual renderers; UI falsely claims identity | OPEN |
| DA-20 | MEDIUM | 5 | Double-tap convert/create duplicates documents | OPEN |
| DA-21 | MEDIUM | 3 | Export "Save" false-success (null stream) / silent no-op after process death | OPEN |
| DA-22 | MEDIUM | 3 | XLSX formula cells mangled on import (Files.kt:278-331) | OPEN |
| DA-23 | MEDIUM | 4 | Silent piece-colour auto-match; case-sensitive material keys | OPEN |
| DA-24 | LOW | 7 | Summary label "Tax (AED 5.0%)" (ProformaScreens:866) | OPEN |
| DA-25 | LOW | 6 | Version string hardcoded ×3 (gradle, AboutScreens:60, HomeScreen:159) | OPEN |
| DA-26 | MEDIUM | 7 | Docs describe removed Step-4 estimator/surcharge as current | OPEN |
| DA-27 | LOW | 7 | Dead code (`globalIndexByLocal`, no-op loop), label-keyed field state | OPEN |
| DA-28 | LOW | 2 | `isEmpty` ignores qty/price → validation skips rows (Models.kt:67) | **VERIFIED** (`19db2c3`: `isEmpty` includes qty/price; price finite≥0 validated) — CI tests executed; not APPROVED |
| DA-29 | LOW | 7 | Heavy snapshot/preview work inside composition per keystroke | OPEN |
| DA-30 | LOW | 6 | A11y semantics gaps (ClayDropdown, bottom bar targets, per-table metricMode) | OPEN |
| DA-31 | LOW | 2 | Lenient parsing masks corruption; schema `version` written never read | **VERIFIED (essentials)** (`19db2c3`: version gate + strict section types + `requireId` → Phase 1 recovery) — CI tests executed for pure rules; remainder: currency/status `normalize` pass-through unchanged, documented for Phase 7 disposition; not APPROVED |
| DA-32 | HIGH | 6 | Release signing not wired; targetSdk 35 vs Play API-36 deadline | OPEN |
| RB-01 | RISK | 4 | Optimizer runtime/cancellation on very large jobs | OPEN |
| RB-02 | RISK | 4 | Multi-start re-expands pieces per combo | OPEN |
| RB-03 | RISK | 3 | PDF double-render cost; paint allocation churn | OPEN |
| RB-04 | RISK | 3 | `truncate()` O(n²) on giant strings → export hang | OPEN |
| RB-05 | RISK | 5 | String BasicTextField cursor jumps (device-verify) | OPEN |
| RB-06 | RISK | 5 | Index-keyed table rows after deletion (Common.kt:1019) | OPEN |
| RB-07 | RISK | 5 | Clay shadow overdraw in lists | OPEN |
| RB-08 | RISK | 3 | cacheDir/exports never pruned | OPEN |
| RB-09 | RISK | 1 | No fsync before rename → power-loss empty file | **VERIFIED** at JVM/CI level (`eb53ea2` file+dir fsync, backup rotation; `5b6ceba` ATOMIC_MOVE) — CI tests executed green; physical power-loss behaviour device-unverified; not APPROVED |
| RB-10 | RISK | 6 | Android 16 behaviour deltas to verify at API-36 bump | OPEN |

Counts: 32 DA (1 CRITICAL, 7 HIGH, 14 MEDIUM, 7 LOW… DA-26 counted MEDIUM in audit;
see FULL_AUDIT) + 10 RB. Every ID above must remain traceable here until resolved
(VERIFIED in its phase) or explicitly accepted by the user as a documented limitation.

---

## Phase definitions and acceptance criteria

### PHASE 1 — Business Data Protection (DA-01, DA-02, RB-09) · APPROVED, IN PROGRESS
Protect the JSON business-data store against corruption: preserve corrupt files in
recoverable quarantine; reliable backup and restoration (last-known-good); serialised
concurrent persistence; safe atomic replacement; interrupted-write and storage-failure
handling; backward-compatible loading with existing data/migrations; **no destructive
migration or reset**.
*Acceptance:* corrupt main + good backup → transparent recovery to backup with corrupt
file quarantined and user notified; both corrupt → quarantined, user notified, fresh
start without destroying evidence; concurrent saves never tear or lose updates;
failed/interrupted writes leave previous good data intact; stale tmp files cleaned;
existing v1 files load unchanged. Regression tests written for each scenario
(execution recorded honestly — see Environment note).

### PHASE 2 — Calculation and Input Safety (DA-03, DA-04, DA-14, DA-15, DA-17, DA-28, DA-31)
Fix qty-0 resurrection (reload + import); validate discount/tax limits (0–100) so
customer totals can never go negative/nonsensical; review all financial/glass-calc
input boundaries (decimal caps, non-finite guards, overflow); document-number
high-water marks + uniqueness; stocks-empty semantics; `isEmpty` validation contract;
read schema `version` and validate parsed essentials. Preserve legitimate manual
pricing and existing business rules. *Acceptance:* boundary/fuzz tests green;
150 % discount and 400-digit paste cannot corrupt totals or crash.

### PHASE 3 — Import/Export Security and Reliability (DA-05, DA-16, DA-18, DA-21, DA-22, RB-03, RB-04, RB-08)
ZIP-bomb defences (entry-count, per-entry and total decompressed-size, picked-file
size caps; streaming where feasible); formula-cell `<v>` handling; CSV formula-injection
neutralisation; honest save-to-device results surviving process death; PDF panel
pagination (no clipped terms/charges); export-cache pruning; PDF perf (`truncate` cost).
*Acceptance:* hostile fixtures rejected gracefully with messages; no crash, no partial
import; long-terms PDF complete across pages.

### PHASE 4 — Optimizer and Cut-List Correctness (DA-06, DA-08, DA-09, DA-23, RB-01, RB-02)
Expanded-piece ceiling enforced *before* allocation; true stage = split-tree depth per
sheet; remnant sheets record only their own cuts (exact `totalCutSteps`); material-key
normalisation + reported colour substitutions; geometry/kerf/margin/rotation/quota/
conservation validation; cooperative cancellation; deterministic + stress tests.
*Acceptance:* cut lists executable as printed; invariant tests (no overlap, in-bounds,
conservation) green under stress; oversize jobs rejected with a message, not OOM.

### PHASE 5 — Unsaved-Work Protection (DA-10…DA-13, DA-20, RB-05…RB-07)
Audit every screen/workflow where input can be lost (Back, nav-bar switches, process
death, picker flows); dirty-tracking + discard confirmations; draft autosave/restore or
saveable state; delete confirmations everywhere; single-flight create/convert actions;
no duplicate records, no unintended automatic saves. *Acceptance:* rotation, process-kill,
and accidental-Back drills lose no work silently; lifecycle tests recorded.

### PHASE 6 — Android Platform and Google Play Readiness (DA-07, DA-25, DA-30, DA-32, RB-10)
Edge-to-edge insets correct at current target; target SDK at the currently-required
Play API level (API 36 — verify at submission) with AGP/Kotlin/Compose refresh;
Android behaviour-change review; production signing wired without committing secrets;
CI runs unit tests + lint + release build, triggers on `main`; signed AAB produced
when user credentials available; R8/shrink/manifest/permissions/backup verified;
Play Console tasks clearly separated into "no account needed" vs "account/approval
needed". *Acceptance:* signed AAB builds in CI; pre-launch report clean on API-36 image.

### PHASE 7 — Documentation and Product Consistency (DA-19, DA-24, DA-26, DA-27, DA-29)
Correct README/FORMULAS claims (removed estimator/surcharge, test-coverage claims);
reconcile privacy/terms wording with real behaviour (e.g. optimisation-results nuance);
unify preview and PDF generation (preview from actual PdfDocument pages) or correct
identity claims; remove dead code; composition-path perf. *Acceptance:* every
user-facing claim matches generated output; no removed feature described as available.

### PHASE 8 — Expanded Testing and Final Release Qualification (all findings)
Expand unit/integration/instrumented coverage per TEST_BASELINE §5; migration/recovery
drills; hostile-file and lifecycle/device matrix; full CI + release builds; final
qualification report separating **build-verified**, **test-verified**, and
**physically device-verified** results. *Acceptance:* every DA/RB row is VERIFIED with
recorded evidence or explicitly accepted as a limitation by the user.

---

## Cross-phase dependencies (do not assume single-phase ownership)

- DA-02→DA-01: the write race can manufacture the corruption DA-01 must survive.
  (Both Phase 1 by design.)
- DA-11 (Phase 5) amplifies DA-05/DA-17 crashes (Phase 3/2): a crash mid-edit loses
  the draft. Fixes are independent; urgency is not.
- DA-07 (Phase 6) is a prerequisite for the API-36 bump inside DA-32 (Phase 6).
- DA-19 (Phase 7) depends on DA-18 pagination decisions (Phase 3) if previews are
  unified onto PdfDocument pages.
- DA-06 (Phase 4) interacts with DA-03 import qty (Phase 2): import caps land first.
- Phase 8 re-verifies everything; no phase is VERIFIED by its own report alone —
  execution evidence is required (Rule 3/5).

## Evidence and approval log

- **2026-12-26 — Phase 0 complete (read-only audit).** Three audit docs created
  (uncommitted at audit time; committed with Phase 1 groundwork). No code changed.
- **2026-12-26 — Phase 1 APPROVED by user** (instruction: "I approve implementation
  of Phase 1 only… STOP. Do not begin Phase 2.").
- **Phase 1 baseline (recorded before modification):**
  - HEAD `1625027` ([bot] dist APK, run 23) on `arena/a1b6aacc-proglass`;
    worktree clean except untracked root `ProGlass-debug.apk` + the 3 Phase 0 docs.
  - CI baseline: GitHub Actions run **51985813119 SUCCESS** (`assembleDebug` only,
    commit `7c922cf`) — compile-green at baseline. Bot commit `1625027` present.
  - Unit-test baseline: **NOT EXECUTABLE in this sandbox** (no JDK/SDK —
    `java`/`javac`/`kotlinc` absent, `ANDROID_HOME` unset). Existing 11 tests:
    statically traced in TEST_BASELINE (10 predicted pass, 1 likely pass),
    **never executed** in CI (workflow runs no tests) or locally. Recorded as
    UNKNOWN execution status — the Phase 1 entry criterion from TEST_BASELINE
    ("recorded green testDebugUnitTest run") **cannot be met in this environment**
    and is explicitly carried as a Phase 6 CI deliverable; Phase 1 proceeds with
    compile verification via CI + honestly-unexecuted regression tests.
  - Environment limitation stands for all phases until Phase 6 CI executes tests
or a JDK-equipped machine is used. Physical-device verification: none yet,
reported separately whenever it exists (Rule 7).
**Update (2026-12-26, Phase 1 corrections):** unit tests now execute in CI via
`.github/workflows/unit-tests.yml` (`testDebugUnitTest`, totals emitted as a check-run
annotation; reports uploaded as artifacts). The sandbox itself remains JDK-less; CI is
the execution venue. First full-suite execution: 25/25 passed (run 51990130958).
- **2026-12-26 — Phase 1 IMPLEMENTED (not VERIFIED, not APPROVED).** Starting HEAD
  `1625027` → code commit `eb53ea2` → bot APK commit `01a9325`; report:
  `docs/PROGLASS_PHASE1_COMPLETION_REPORT.md`. New `StoreFile` engine (mutex-serialised
  saves with payload built in-lock, tmp+fsync+atomic rename, last-known-good
  `.bak.json` rotation, quarantine-and-recover loading, tmp cleanup); `Store.kt`
  parsing/migrations untouched. Build: CI run **51987883467 SUCCESS** (`assembleDebug`
  only — compile evidence, Rule 4/5). Tests: 12 written (`StoreFileTest`), **0 executed,
  not compile-verified** (no JDK; workflow runs no tests). DA-01/DA-02/RB-09 stay OPEN in
  the tracker as "implemented, verification pending". User approval of the Phase 1
  result: PENDING. **Phase 2 NOT STARTED — awaits explicit approval.**
- **2026-12-26 — Phase 1 verification corrections applied; Phase 1 VERIFIED.**
  Post-review items fixed in `5b6ceba`: (A) root recovery dialogs (recovered vs
  fresh-start, shown once until acknowledged, `loadWarning` snapshot state) + saveError
  dialog with editor success popups gated on persist outcome; (B) atomic-only
  replacement via `Files.move(ATOMIC_MOVE)` (API 26 = minSdk), no copy fallback,
  fail-safe with backup preserved, +2 replacement-failure tests; (C) new
  `unit-tests.yml` CI workflow executing the suite. **Actual results: tests=25,
  failures=0, errors=0, skipped=0** (CI run 51990130958; green also on 51989416925,
  51989712228, 51989920317). One APK run's bot-publish step failed on a concurrent-push
  race (build step succeeded; corrections APK `1408201` published by the prior run).
  DA-01/DA-02/RB-09 → VERIFIED (device behaviour still unverified, Rule 7). User
  approval of Phase 1 result: PENDING. **Phase 2 NOT STARTED — awaits explicit approval.**
- **2026-12-26 — Phase 2 VERIFIED (not APPROVED).** User authorised Phase 2 only.
  Starting HEAD `94e981c` (baseline dispatched pre-edit: unit run 51991419792 = 25/25,
  build run 51991422602 SUCCESS) → code commit `19db2c3` → bot APK `50bf577`; report:
  `docs/PROGLASS_PHASE2_COMPLETION_REPORT.md`. DA-03 (qty-0 preserved store+import),
  DA-04 (0–100% validation; calc legacy guard; 150% can no longer produce negative
  totals), DA-14 (persisted high-water numbering + uniqueness), DA-15 (explicit-empty
  stocks respected), DA-17 (decimal caps/finite guards; Money non-finite-safe; Long/Double
  overflow fixes), DA-28 (`isEmpty` qty/price + price validation), DA-31 (version gate +
  strict sections/ids, essentials scope). **Tests executed: 59/59 passed** (run
  51991883850; +34 new in `InputSafetyTest`), build SUCCESS (run 51991883926). Device
  verification: none. DA-06 import qty ceiling remains Phase 4; DA-31 currency/status
  remainder documented for Phase 7. User approval of Phase 2 result: PENDING.
  **Phase 3 NOT STARTED — awaits explicit approval.**

## Session log

- 2026-12-26 · Phase 0 audit (read-only) delivered; roadmap created; Phase 1 started
  (DA-01/DA-02/RB-09). Phases 2–8 NOT STARTED, awaiting per-phase approval.
- 2026-12-26 · Phase 1 implemented (`eb53ea2`), CI 51987883467 green, tests written but
  NOT EXECUTED; completion report filed; **STOP** — Phase 2 not begun, awaiting user
  approval of Phase 1 result and explicit approval to proceed.
- 2026-12-26 · Phase 1 corrections after independent review (`5b6ceba`): warnings
  surfaced, atomic-only replacement, CI test execution (**25/25 passed**, run
  51990130958) → Phase 1 **VERIFIED** (approval pending); **STOP** — Phase 2 not begun.
- 2026-12-26 · Phase 2 implemented (`19db2c3`) after user authorisation: DA-03/04/14/15/
  17/28/31 fixed; **59/59 tests executed green** (run 51991883850), build green
  (51991883926); completion report filed; Phase 2 **VERIFIED** (approval pending);
  **STOP** — Phase 3 not begun, awaiting user approval.
