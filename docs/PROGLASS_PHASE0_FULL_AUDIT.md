# ProGlass — Phase 0 Full Engineering Audit

**Scope:** read-only audit of the complete repository (all Kotlin source, resources,
Gradle configuration, GitHub Actions workflow, and publishing documents) against the
ten Phase 0 priority areas: AppStore persistence, calculation formulas, optimizer
geometry, file import/export engines, every Compose screen, Manifest/platform/Play
readiness, dependencies/toolchain, CI reliability, Play/privacy documentation truthfulness,
and test coverage.

**Audit constraints honoured:** no production source, Gradle configuration, existing
documentation, workflow, or artifact was modified; nothing was committed or pushed.
No dependencies were installed and no SDK configuration was changed. The only files
created by this phase are the three Phase 0 documents.

**Execution limitation (material):** this sandbox has **no JDK and no Android SDK**
(verified: `java` not found, `/usr/lib/jvm` absent, `ANDROID_HOME` unset). Gradle
tasks and unit tests therefore **could not be executed** during Phase 0. All findings
below are established by complete source reading and manual code tracing. Where a
finding depends on runtime behaviour that cannot be proven statically, it is placed
in Part B (Potential Risks) rather than Part A (Confirmed Defects). "Confirmed" means
the defect follows deterministically from the code as written.

---

## 1. Coverage statement

Every Kotlin source file was read in full, except the three Compose document-preview
tails noted below, which were verified by targeted grep for indexing/crash patterns
(none found) after reading their entry points and structure.

| Area | Files read (lines) |
|---|---|
| Entry | `MainActivity.kt` (206) |
| Model | `model/Models.kt` (489) |
| Core | `core/Store.kt` (782), `core/Calc.kt` (261), `core/Files.kt` (1499) |
| Optimizer | `optimize/Optimizer.kt` (677) |
| UI | `ui/Theme.kt` (189), `ui/Common.kt` (1411), `ui/HomeScreen.kt` (331), `ui/InquiryScreens.kt` (1033), `ui/ProformaScreens.kt` (1271), `ui/LpoScreens.kt` (615), `ui/CompanyScreens.kt` (444), `ui/OptimizationScreen.kt` (590), `ui/AboutScreens.kt` (593), `ui/SplashScreen.kt` (215) |
| Tests | `CalcTest.kt` (68), `OptEngineTest.kt` (100) — inventoried and statically traced, **not executed** (no JDK) |
| Build | `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`, `app/build.gradle.kts`, `app/proguard-rules.pro` |
| Platform | `AndroidManifest.xml`, `res/xml/file_paths.xml`, `res/values/*`, `res/values-v31/themes.xml`, launcher/splash drawables, mipmap sets |
| CI | `.github/workflows/build-apk.yml` |
| Docs | `README.md`, `docs/PLAY_STORE.md`, `docs/FORMULAS_AND_FORMATS.md`, `docs/OPTIMIZATION_ENGINE.md`, `docs/PRIVACY_POLICY.md`, `docs/TERMS.md`, `.gitignore` |

Total Kotlin inspected: **10,774 lines** (10,606 main + 168 test).
Partial-read disclosure: `InquiryDocumentPreview` tail (InquiryScreens.kt ≈L980–1033),
`LpoDocumentPreview` tail (LpoScreens.kt ≈L470–615), and the SplashScreen canvas-drawing
body were skimmed/grep-verified rather than read word-for-word; all three follow the
already-read preview patterns and contain no additional logic beyond layout.

## 2. Severity scale

- **CRITICAL** — destroys user/business data or crashes on ordinary use.
- **HIGH** — wrong money/results on customer documents, crash on plausible input,
  or blocks Play submission.
- **MEDIUM** — data-loss UX gaps, silent misbehaviour, misleading outputs.
- **LOW** — cosmetic, hygiene, or edge-case issues with contained impact.

## 3. Executive summary

ProGlass is a genuinely offline, permission-free Compose app with a sound core
formula layer and a faithful guillotine optimizer port. The architecture is coherent
and the Play posture (no INTERNET, no permissions, no SDKs) is real, not aspirational.

The material risks concentrate in four places:

1. **The single-file JSON store can annihilate all business data silently** if the
   file is ever corrupted (including by the app's own unlocked concurrent writes) —
   there is no backup copy, no quarantine, and no user warning (DA-01, DA-02, DA-31).
2. **Money inputs are unbounded where it matters most** — discount/tax percentages
   above 100 % produce negative customer totals; oversized numeric pastes crash the
   app (DA-04, DA-17).
3. **Imported files are trusted completely** — a crafted .xlsx can OOM-crash the app
   via unbounded ZIP decompression, and exported CSVs allow spreadsheet formula
   injection through the free-text Glass Ref field (DA-05, DA-16).
4. **Optimizer cut lists mislead the cutting operator** — the recorded "stage" number
   cycles 1→2→3 arbitrarily and is shared across sheets, and remnant sheets duplicate
   their parent sheet's cut history (DA-08, DA-09).

Platform/Play: insets are not handled at targetSdk 35 (Android 15+ edge-to-edge is
enforced by the system), the release signing configuration is not wired, targetSdk 35
faces the Play API-36 deadline for late-2026 submissions, and CI never runs the unit
tests. Documentation in two places describes a removed pricing estimator as if current.

**Counts (Part A, confirmed):** 1 CRITICAL, 7 HIGH, 14 MEDIUM, 7 LOW.
Part B lists 10 potential risks requiring device/runtime verification.

---

## PART A — CONFIRMED DEFECTS

### DA-01 · CRITICAL · Corrupt store file silently wipes ALL business data
- **Location:** `core/Store.kt:75-104` (`load()`, failure branch via `seedDefaults()` at L99; `seedDefaults` L106-120) and `persistLocked()` L381-403.
- **Explanation:** `load()` parses the single JSON document inside one `runCatching`. Any failure — truncated file, invalid JSON, an I/O error, a root value of the wrong type — falls through to `seedDefaults()`, which resets every collection to empty/defaults in memory. The corrupt file is not preserved (no `.bak`, no quarantine copy), the user is shown **no warning**, and the **next successful save of anything** (even toggling the theme) calls `persistLocked()`, permanently overwriting the original file with the empty state. Because all parsers use lenient `opt*` accessors (see DA-31), the only failures caught are blunt ones (malformed JSON syntax, read errors) — precisely the cases where the data is most recoverable by a human, and precisely where the app chooses total amnesia. A secondary hazard: fields are assigned sequentially inside the `runCatching` block (L85-95), so a failure late in the block leaves a half-loaded state which `seedDefaults()` then also discards.
- **Reproduction:** write the app some data; corrupt one byte of `filesDir/proglass-store.json` (e.g. truncate the file, or a power-loss during a non-atomic fallback write — see DA-02); relaunch → app opens to an empty workspace with default stocks; tap any save → original data unrecoverable.
- **Business impact:** inquiries, proformas, LPOs, companies, stocks and profile — the entire order book — lost with no recovery path and no explanation. For a fabricator this is a business-continuity event, not an inconvenience.
- **Recommended correction:** (a) before overwriting, copy the previous good file to `proglass-store.bak.json` (keep last-known-good); (b) on parse failure, attempt `.bak` recovery; (c) if both fail, **quarantine** the corrupt file as `proglass-store.corrupt-<timestamp>.json` and show a recovery dialog instead of silently seeding; (d) never persist a seeded state over an unrecovered file without explicit user confirmation; (e) add per-record salvage (skip bad records, keep the rest) instead of all-or-nothing.
- **Required regression test:** JVM test feeding truncated/wrong-shape JSON to the loader seam and asserting (i) backup recovery, (ii) quarantine file created, (iii) no silent empty-state persist.

### DA-02 · HIGH · Concurrent persists race on one shared tmp file (can manufacture DA-01 corruption)
- **Location:** `core/Store.kt:379` (`persist()` = `withContext(Dispatchers.IO) { persistLocked() }`, no Mutex) and L381-403; callers launch overlapping saves from UI scopes throughout (`scope.launch { store.saveX(...) }`).
- **Explanation:** every mutation launches its own IO coroutine; two persists can run simultaneously on the IO pool. Both write the **same** `proglass-store.tmp` path (`tmp.writeText(...)`), then rename. Interleavings include: torn/interleaved tmp content → renamed into place → corrupt main file → DA-01; and lost-update (older persist renames last, silently reverting a newer mutation, e.g. a just-saved proforma disappears after restart). `load()`'s initial `persistLocked()` (L79) participates in the same unlocked regime. The rename fallback (`file.writeText(tmp.readText())`, L≈399-402) is additionally non-atomic and reads the whole tmp back into memory.
- **Reproduction:** double-tap Save in an editor (buttons are not debounced/disabled while saving), or save while the Optimization screen persists stocks; on a multi-hardware-thread device the two IO coroutines interleave.
- **Business impact:** rare but catastrophic — torn file triggers DA-01 total wipe; lost-update silently drops the latest document.
- **Recommended correction:** serialise persists with a coroutine `Mutex` (or a single-writer actor/channel) inside `AppStore`; debounce/disable save buttons while a save is in flight; write tmp with buffered stream + `fsync` before rename; drop the read-back fallback or make it write-then-rename a second tmp.
- **Required regression test:** concurrency test issuing N parallel saves with distinct records and asserting the final file parses and contains all N (instrumented or Robolectric-level; requires a filesystem seam).

### DA-03 · HIGH · Quantity 0 is silently resurrected to 1 — on reload and on import
- **Locations:** `core/Store.kt:627` (`qty = o.optInt("qty", 1).let { if (it <= 0) 1 else it }` in `parseLines`) and `core/Files.kt:381` (`val qty = parseInt(cell(row, 5)).let { if (it <= 0) 1 else it }` in `LineImport.fromRows`).
- **Explanation:** the UI deliberately allows a cleared Qty cell to mean 0 (blank display), and 0 correctly contributes nothing while editing. But persistence coerces ≤0 back to 1, so a row the user blanked reappears with Qty 1 after restart — directly contradicting the product rule "0 must not reappear/be usable". The import twin is worse: a spreadsheet row with a blank or 0 Qty imports as Qty 1, fabricating pieces (and therefore SQM and money) that were never in the customer's file. Note the import path also never caps qty (see DA-06).
- **Reproduction (store):** clear Qty on a line, Save, kill and relaunch → Qty shows 1. **(import):** import a CSV with an empty Qty cell → line arrives with qty 1 and contributes SQM/price.
- **Business impact:** inflated quotes/invoices; phantom pieces sent to cutting optimization.
- **Recommended correction:** preserve 0 semantics end-to-end (store 0 as 0; import blank/0 qty as 0 and let validation/skip logic decide visibility — rows with qty 0 already contribute 0 everywhere via `SqmCalc.total`'s qty≤0 guard). If import should skip qty-0 rows, skip them explicitly and count them as skipped rather than inventing 1.
- **Required regression test:** round-trip JSON test with qty 0 asserting 0 survives; import test with blank-qty row asserting qty 0 (or counted skip), never 1.

### DA-04 · HIGH · Discount % and Tax % are unbounded — totals go negative on customer documents
- **Locations:** `core/Calc.kt:209-218` (`totals()`: discount L213, tax L215 — no clamping); UI entry points `ui/ProformaScreens.kt:813-814`, `ui/LpoScreens.kt:225-226` (unbounded `DoubleField`); `model/Models.kt:378-386` (`validateProforma` checks only customer/project/lines — no percent bounds). Contrast: the *default* tax setter is clamped (`Store.kt` `setDefaultTaxPercent` coerces 0..100) — per-document percents are not.
- **Explanation:** typing Discount 150 (% is not enforced anywhere) yields `taxable = subtotal − 1.5×subtotal < 0`, negative tax, and a negative GRAND TOTAL that flows unchanged into the on-screen summary, Excel Summary sheet, and the printed A4 PDF waterfall. Tax 250 % similarly inflates the total. Negative values cannot be typed (digit filter), but >100 % is trivially reachable, including by paste.
- **Reproduction:** PI editor → Summary: Discount % = 120 → summary shows negative taxable/grand total; export PDF → customer-facing negative invoice.
- **Business impact:** financially wrong documents issued to customers; potential tax-compliance exposure.
- **Recommended correction:** clamp/coerce at all three layers — UI field range (0..100), `ValidationLimits` error, and defensive clamp in `PiCalc.totals` (and `parseProformas`/`parseLpos` on load). Decide policy for discount ==100 (zero total is legitimate; >100 is not).
- **Required regression test:** CalcTest cases: discount 100 → taxable 0; discount 150 via model → clamped/validation error; tax 0 and 100 boundaries.

### DA-05 · HIGH · XLSX import decompresses unbounded ZIP entries into memory (zip-bomb OOM)
- **Locations:** `core/Files.kt:201-213` (`readFirstSheet`, `zip.readBytes()` per entry at L206 into a full `Map<String, ByteArray>` of **every** entry) and `ui/Common.kt:762` (the whole picked file is read into a `ByteArray` before parsing).
- **Explanation:** there are no limits on entry count, per-entry size, or total decompressed size. A small crafted .xlsx (e.g. 5 MB compressing to >1 GB of `sharedStrings.xml`) is fully materialised in heap → `OutOfMemoryError` crash. The file typically comes from a customer/supplier — i.e. from the least-trusted source in this business flow. A merely *large legitimate* workbook (photos embedded, thousands of rows) can also exhaust memory on low-RAM devices.
- **Reproduction:** import a zip-bomb .xlsx (or a legit 80 MB workbook) via any Import button → app crashes instead of reporting an oversized file.
- **Business impact:** crash on a routine operation prompted by a customer file; loss of unsaved editor state (compounds DA-11).
- **Recommended correction:** stream instead of slurping: cap picked-file size (e.g. 25 MB) before reading; during ZIP iteration cap entries (≈64), per-entry bytes (e.g. 16 MB) and total (≈64 MB) with a bounded copy; parse shared strings/sheet via streaming pull parser over the entry stream where feasible; surface a specific "file too large" message.
- **Required regression test:** unit/instrumented test with a synthetic bomb entry asserting a guarded rejection (no OOM, error message path taken).

### DA-06 · HIGH · Optimizer `expand()` unfolds quantity without any cap → OOM/hang
- **Locations:** `optimize/Optimizer.kt:519` (`repeat(p.qty) { out += ExpandedPiece(...) }`); reachable quantities: manual piece qty up to 9,999,999 (`ui/Common.kt:471` `IntField` `take(7)` digits, used at `ui/OptimizationScreen.kt:517`); imported piece qty is uncapped (`core/Files.kt:381` area — `LineImport` caps W/H at 20,000 but not qty; document validation's 100,000 cap, `Models.kt:351`, only runs when a document is *saved*, not when pieces are imported into the optimizer).
- **Explanation:** `optimize()` computes `totalExpanded = expand(validPieces).size` (L≈595) — allocating the full unfolded list before the >2000-piece multi-start guard can engage. A single piece row with qty 9,999,999 allocates ~10⁷ objects (hundreds of MB) → OOM crash. Even qty ≈200k makes the subsequent pack effectively hang (see RB-01).
- **Reproduction:** Optimization screen → set a piece Qty to 9999999 (or import pieces summing huge) → Run → crash/hang.
- **Business impact:** crash; if a customer inquiry with an erroneous qty 500000 line is imported, the app dies mid-workflow.
- **Recommended correction:** enforce a hard expanded-piece ceiling (e.g. ≤50,000 with a clear message) checked from raw qty sums *before* expansion; cap qty at entry points (piece editor, import — reuse `MAX_QTY_PER_LINE`); make the >2000 single-strategy path still bounded-time.
- **Required regression test:** optimizer test asserting oversize input is rejected/clamped without allocating; import test asserting qty cap counts as skipped.

### DA-07 · HIGH · No window-inset handling at targetSdk 35 — Android 15+ edge-to-edge obscures UI
- **Locations:** `app/build.gradle.kts` (`targetSdk = 35`); `AndroidManifest.xml` (theme sets `statusBarColor`/`navigationBarColor`, which the system ignores under enforced edge-to-edge); **absence evidence:** zero occurrences of `enableEdgeToEdge`, `WindowInsets`, `navigationBarsPadding`, `statusBarsPadding`, or `safeDrawing` in `app/src/main/java`. `ui/HomeScreen.kt` `ProGlassBottomBar` is aligned `BottomCenter` with no nav-bar inset; `MainActivity.kt` applies no insets (the 86.dp bottom padding is hardcoded).
- **Explanation:** from Android 15, apps targeting API 35 are forced edge-to-edge: the system draws behind status/navigation bars and the app owns inset avoidance. TopAppBar (Material3) self-applies the top inset, so headers survive; the custom floating bottom bar and several screens' bottom content (list footers, editor Save buttons at screen bottom, Home footer text) sit **under** the gesture pill / 3-button nav bar — partially obscured and, in 3-button mode, with tap targets covered. This is deterministic on Android 15+ devices, i.e. most new phones.
- **Reproduction:** install on Android 15+ → bottom navigation bar overlaps the app's floating menu/editor actions.
- **Business impact:** degraded/broken primary navigation on current devices; Play pre-launch report screenshots would show it; reviewers may flag broken functionality.
- **Recommended correction:** call `enableEdgeToEdge()` (or WindowInsetsController) in `MainActivity`, apply `navigationBarsPadding()`/`safeDrawingPadding()` to the bottom bar container and screen roots, and replace fixed 86.dp spacer hacks with inset-aware padding. Verify with 3-button and gesture nav.
- **Required regression test:** instrumented/UI test or layout inspection asserting bottom-bar bounds exclude the navigation-bar inset (API 35 emulator pre-launch screenshot review at minimum).

### DA-08 · HIGH · Optimizer cut-list "stage" numbers are fabricated (cycle 1→2→3, shared across sheets)
- **Location:** `optimize/Optimizer.kt:419` — `stage = 1 + (stage % 3)` after each best-fit placement; `stage` is a single `var` for the whole `pack()` call (all sheets), passed to `split()` (L≈340-365) which stamps it onto every `CutStep`. Placements into newly opened sheets (the `openSheetFor` branch) do **not** advance the counter at all. `CutStep.stage` is documented (L≈165) as "1 = first-stage cut on the raw sheet, 2 = within-strip, …".
- **Explanation:** a guillotine stage is a property of split-tree depth within one sheet (strip cuts first, then cross-cuts within strips). The implementation instead cycles a global counter modulo 3, so the exported CutList/PDF "stage" column is meaningless noise that resets mid-sheet, continues across sheets, and skips increments on some placements. `docs/OPTIMIZATION_ENGINE.md` even documents the cycling as intended port behaviour — porting a reference bug faithfully does not make the output correct for a"(phone) operator standing at a cutting table.
- **Reproduction:** run any optimization with ≥4 pieces; export CutList → stages read 1,2,3,1,2,3… unrelated to which cuts must precede others; second sheet continues the sequence instead of restarting at 1.
- **Business impact:** operator following stage order cuts strips in the wrong sequence → damaged panes, wasted glass, wrong sizes.
- **Recommended correction:** compute true stage = depth of the free rectangle in the split tree for that sheet (track depth alongside each `IntRect`, or derive stage from the cut's parent rectangle). Restart per sheet. Until fixed, remove/rename the column so operators don't trust it.
- **Required regression test:** unit test on a known layout asserting stage sequence equals split-tree depths per sheet (e.g. first cuts on a fresh sheet are stage 1; cross-cuts within a strip are stage 2).

### DA-09 · MEDIUM · Remnant sheets duplicate their parent sheet's entire cut history
- **Location:** `optimize/Optimizer.kt:452` — `ctx.cuts += d.sheet.cuts // keep parent cut history visible on the remnant sheet`; consequence in `OptResult.totalCutSteps` (L≈237, sum over all sheets) and exports `core/Files.kt` `optimizationCutsRows` (L473+) / `optimizationPdfBytes` (L1435+).
- **Explanation:** every repair-pass remnant `SheetResult` carries a copy of all cuts already recorded on its parent. The parent sheet also lists them, so (a) "Total cuts" double-counts, (b) the CutList and PDF print the parent's full history again under the remnant sheet number, inflating the operator's work list, and (c) new remnant cuts continue `seq` from the parent's count, producing sequence numbers that collide in meaning across the two sheets.
- **Reproduction:** force an unplaced piece that fits a donor remnant (repair pass); export → remnant sheet repeats parent cuts.
- **Business impact:** inflated cut counts; operator confusion/rework; customer-facing PDF cut list looks wrong.
- **Recommended correction:** remnant sheets should record only cuts made *within* the remnant (plus optionally one referencing cut that separated the remnant). Exclude inherited history from `totalCutSteps` at minimum.
- **Required regression test:** test constructing a repair-pass scenario asserting remnant cutSteps contain no parent-history duplicates and totalCutSteps equals distinct executed cuts.

### DA-10 · MEDIUM · No unsaved-changes protection — Back silently discards all editor work
- **Locations:** `MainActivity.kt:86-100` (`push`/`pop`, `BackHandler { pop() }`); every editor's `onBack = { pop() }` (Inquiry/Proforma/LPO/Company editors); **absence evidence:** grep for `unsaved|discard|dirty` across `ui/` finds only a comment (`ProformaScreens.kt:432`).
- **Explanation:** long PI entries (specs + dozens of lines + charges) can be lost by one accidental back tap or edge-swipe, with no confirmation and no draft retention. Combined with DA-11 (process death), this is the most likely *everyday* data-loss path for users.
- **Reproduction:** type 20 lines in the PI editor, press Back (or system gesture) → all edits gone, no prompt.
- **Business impact:** lost quoting work; user distrust; rework.
- **Recommended correction:** dirty-tracking per editor (snapshot comparison) + confirmation dialog on Back when dirty ("Discard changes?"); ideally draft autosave (see DA-11 correction).
- **Required regression test:** UI test: edit → Back → dialog appears; confirm discard leaves store unchanged; cancel returns to editor with edits intact.

### DA-11 · MEDIUM · Process death destroys all in-progress editing (zero `rememberSaveable`; in-memory nav stack)
- **Locations:** `MainActivity.kt:85` (`val stack = remember { mutableStateListOf<Screen>(...) }` — not saveable; `Screen` graph is not `Parcelable`/`SavesState`-compatible); codebase-wide **0** occurrences of `rememberSaveable`; all editor field state is plain `remember`.
- **Explanation:** rotation is currently masked by `android:configChanges="orientation|screenSize|keyboardHidden"` (Manifest), which prevents Activity recreation. But process death — incoming call pressure, low-memory kill, switching apps during a long PI entry, OS killing the backgrounded app — wipes the nav stack (user lands on Home) and every editor's unsaved fields/lines. The longer the document, the more painful the loss. This also breaks the platform expectation that rotation/process-death are survivable (Play pre-launch and Android quality guidelines test rotation; process-death is a standard QA scenario).
- **Reproduction:** open PI editor, enter data, background the app, simulate process death (don't-keep-activities / `adb shell am kill`) → relaunch lands on Home; draft gone.
- **Business impact:** lost work on ordinary multitasking; perceived instability.
- **Recommended correction:** introduce draft autosave to the store (persist editor snapshot on change, debounced) or migrate editor state to `rememberSaveable`/ViewModel+`SavedStateHandle`; make the nav stack saveable (`rememberSaveable` with a `Saver`, or Navigation Compose with arguments). Minimum viable: autosave drafts + restore prompt.
- **Required regression test:** instrumented test rotating + killing/recreating the Activity mid-edit asserting field/line state survives.

### DA-12 · MEDIUM · List-screen Delete buttons destroy documents instantly, no confirmation
- **Locations:** `ui/InquiryScreens.kt:169` (`TextButton { scope.launch { store.deleteInquiry(inq.id) } }`) and `ui/ProformaScreens.kt:168` (identical pattern for `deleteProforma`).
- **Explanation:** editors correctly gate deletion behind `ConfirmDialog`, but the lists — where a mis-tap is *more* likely (small text buttons, scrolling) — delete irreversibly on first tap. There is no undo, no trash, and `allowBackup="false"` means no external copy exists.
- **Reproduction:** Inquiry list → tap Delete on the wrong row → document and all lines permanently gone.
- **Business impact:** accidental destruction of quotes/invoices; unrecoverable.
- **Recommended correction:** route both list deletes through the existing `ConfirmDialog`; consider a Snackbar-with-Undo grace period as a second line of defence.
- **Required regression test:** UI test asserting Delete opens confirmation and only the confirm path deletes.

### DA-13 · MEDIUM · Removing a specification group instantly deletes all its lines, no confirmation
- **Location:** `ui/InquiryScreens.kt:684` (`specs.removeAt(specIdx)` + lines remap/filter, trash icon with no dialog). (The Proforma Step-4 equivalent has the same shape.)
- **Explanation:** one tap on the group trash icon drops the spec and every glass line under it from the working copy; a subsequent Save makes the loss permanent. Unlike document delete, there is not even a confirm affordance.
- **Reproduction:** Inquiry editor with 2 specs → tap spec-1 trash → its lines vanish; Save → gone from the record.
- **Business impact:** silent loss of entered sizes that are expensive to re-enter.
- **Recommended correction:** confirmation dialog naming the line count about to be dropped.
- **Required regression test:** UI test for the confirmation gate.

### DA-14 · MEDIUM · Document numbers can duplicate; highest number is reused after deletion
- **Locations:** free-text number fields (`ProformaScreens.kt` StepSummary `ProField("Proforma No.", number, onNumber)` ≈L779; Inquiry editor "INQUIRY NO." field); `core/Store.kt:131-136` `nextNumber` = max(existing)+1; `saveInquiry/saveProforma/saveLpo` only assign a number when blank (Store L143+, L203+, L291+) and never check uniqueness; `ValidationLimits` (Models.kt:378-386) has no number rule.
- **Explanation:** (a) a user can type an existing number (or the same number across two documents via copy/paste habits) and save without complaint — two PIs `PI-2026-004` referring to different customers is a bookkeeping/audit hazard, and inquiry→PI back-links key partly on number strings (`convertedPiNumber`). (b) deleting the highest-numbered document makes the next created document reuse that number, breaking any external reference (emails, customer POs quoting the number).
- **Reproduction:** create PI-2026-001 and PI-2026-002; delete 002; create new PI → it is numbered 002 again. Or manually edit a PI number to duplicate another PI's → saves silently.
- **Business impact:** ambiguous document identity in customer/supplier correspondence; audit-trail confusion.
- **Recommended correction:** persist a per-type/per-year high-water counter in the store (never reuse); validate uniqueness at save with a hard error (allow intentional renumber only by replacement, not cloning).
- **Required regression test:** store test: create→delete-highest→create asserts new number ≠ reused; duplicate-number save asserts rejection.

### DA-15 · MEDIUM · Deleting all stock sheets does not stick — defaults resurrect on restart
- **Location:** `core/Store.kt:92` — `if (stocks.isEmpty()) stocks = defaultStocks()` inside `load()`.
- **Explanation:** an empty stock list is indistinguishable from a never-initialised one, so a user who deliberately deletes every stock sheet (e.g. switching supplier sizes) gets the five factory defaults back after relaunch, silently.
- **Reproduction:** delete all stocks in the optimizer, save stock list, restart → defaults return.
- **Business impact:** wrong stock assumed available → cutting plans computed against phantom sheets if unnoticed.
- **Recommended correction:** seed defaults only when the `stocks` key is absent (first run), not when present-but-empty (`root.has("stocks")`).
- **Required regression test:** store round-trip test: persist empty stocks → load → still empty.

### DA-16 · MEDIUM · CSV export allows spreadsheet formula injection via Glass Ref
- **Location:** `core/Files.kt:40-51` (`CsvIo.write` — quotes/commas/newlines handled, but cells beginning with `=`, `+`, `-`, `@`, tab, or CR are emitted verbatim).
- **Explanation:** GlassRef (and customer/project/custom-charge names in other exports) is free text. A ref such as `=HYPERLINK("http://evil","click")` or `=cmd|' /C calc'!A0` exported to CSV executes as a formula when the customer opens it in Excel/Sheets — the classic CSV-injection pattern. The .xlsx writer is safe here (inline strings); CSV and any CSV-opened-in-Excel path are not.
- **Reproduction:** set a Glass Ref to `=2+5+cmd|...`, export CSV, open in Excel → formula evaluates.
- **Business impact:** malware vector against customers/accounts staff opening ProGlass exports; reputational and liability risk.
- **Recommended correction:** neutralise leading `= + - @ \t \r | %` in string cells (prefix with `'` or space) in `CsvIo.write` for non-numeric cells; apply the same guard in the XLSX writer for defence in depth (some importers evaluate strings).
- **Required regression test:** CsvIo test asserting dangerous-leading-char cells are escaped and round-trip parse returns the literal text.

### DA-17 · MEDIUM · Unbounded decimal fields accept megabyte pastes → Infinity → NumberFormatException crash
- **Locations:** `ui/Common.kt:493` (`DoubleField` filter `isDigit() || it == '.'` with **no length cap**, unlike `IntField.take(7)` L471 and table cells `take(10)` L846); crash sink `core/Calc.kt:23-24` (`BigDecimal.valueOf(v)` throws on NaN/Infinity); reachable fields include Discount %, Tax % (`ProformaScreens.kt:813-814`, `LpoScreens.kt:225-226`), charge rates, custom amounts, and PI line Price (`LineItemEditor` uses `DoubleField`).
- **Explanation:** pasting ≈309+ digits (plausible when pasting from a spreadsheet cell that concatenates values, or a stuck keyboard repeat) parses to `Infinity`; the next recomposition calls `Money.round(Infinity)` → `NumberFormatException` → crash loop on that screen (state is in-memory only, so relaunch recovers — but the crash is deterministic while the field shows the value, and with DA-11 the whole draft is lost). Multiple-dot input (`1.2.3`) additionally desyncs field text from model (shows garbage, model 0) because the sync check treats unparseable as 0.0.
- **Reproduction:** PI Summary → Discount % → paste 400 nines → crash.
- **Business impact:** crash during quoting; draft loss.
- **Recommended correction:** cap decimal field length (mirror `take(10..12)`), reject non-finite parse results (`toDoubleOrNull()?.takeIf { it.isFinite() }`), and make `Money.round` total (coerce non-finite to 0 or clamp) as defence in depth.
- **Required regression test:** CalcTest: `Money.round(Double.POSITIVE_INFINITY)` does not throw; UI field test for length cap.

### DA-18 · MEDIUM · PDF builder clips long panels instead of paginating (terms/charges/info cards)
- **Locations:** `core/Files.kt:951-964` (`termsPanel`: single `ensureSpace(26f + est + 6f)` then draws the whole panel — if the panel is taller than a page it is drawn past the footer/off-page and clipped); `core/Files.kt:877-879` (`chargesPanel` same pattern, `panelH = rows.size * 20f + 36f` never paginates); `wrapLines` hard cap of 40 lines per paragraph at `Files.kt:617`; `infoCards` (`≈L755-790`) similarly single-shot.
- **Explanation:** tables paginate correctly (header repeat exists), but the three panel components assume they fit on one page. Long user terms (the terms field is free multi-line text), many custom charges, or long customer names/notes produce PDFs with content silently cut off mid-panel — including legal terms the customer was supposed to receive. The 40-line `wrapLines` guard additionally truncates any single paragraph beyond ~40 rendered lines without indication.
- **Reproduction:** set PI terms to ~3 pages of clauses → PDF shows the panel overflowing the page bottom/footer with the remainder missing (no continuation page).
- **Business impact:** incomplete contractual terms on issued documents; missing charges on multi-custom-charge PIs.
- **Recommended correction:** paginate panels (split body across pages with continuation, or fall back to flowing paragraphs), remove/raise the 40-line cap with page-break handling inside `wrapLines` consumers.
- **Required regression test:** PDF-content test (render to bytes, assert page count ≥2 and tail marker text present / page-box text extraction contains the final terms line).

### DA-19 · MEDIUM · On-screen "preview" is a separate renderer and visibly diverges from the printed PDF — while UI claims identity
- **Locations:** Compose previews `ProformaDocumentPreview` (`ProformaScreens.kt:970+`), `InquiryDocumentPreview` (`InquiryScreens.kt:855+`), `LpoDocumentPreview` (`LpoScreens.kt:361+`) vs canvas PDFs `proformaPdfBytes`/`inquiryPdfBytes`/`lpoPdfBytes` (`Files.kt:1084/1164/1295`). False-identity claims at `ProformaScreens.kt:837-840` ("exactly what the PDF export prints"), `LpoScreens.kt:306` ("Exactly as printed"), `AboutScreens.kt:300` ("identical on-screen preview").
- **Explanation:** money totals agree (both call `PiCalc`), but layout does not: previews stack the CLIENT/PROJECT cards full-width while PDFs place them side-by-side; previews use `maxLines=2/3` truncation while PDFs use pixel truncation; preview footers always say "Page 1" while PDFs paginate with `Page n / total`; charges rows are formatted differently. A user proof-reading the preview (the natural workflow, and the one the copy promises) approves a document that differs from the one sent. Three near-duplicate preview composables also triple the maintenance surface for every layout change.
- **Reproduction:** long customer name + multi-page PI: preview shows wrapped/stacked layout and "Page 1"; exported PDF shows side-by-side cards, truncated names, and multiple pages.
- **Business impact:** customer-facing surprises; proof-reading gives false confidence in issued documents.
- **Recommended correction:** either (preferred) render the preview from the actual `PdfDocument` pages (bitmap the generated pages — guarantees WYSIWYG and deletes ~750 lines of duplicate layout code), or soften all identity claims and accept divergence. The PDF-groups the preview already computes identically, so the first option is mechanical.
- **Required regression test:** golden test: preview page bitmap ≡ PDF page rendering for a fixture document (or, if kept, a layout-parity checklist test per section).

### DA-20 · MEDIUM · Async create/convert actions lack in-flight guards — double-tap duplicates documents
- **Locations:** Inquiry "Convert to Proforma Invoice" (`InquiryScreens.kt:790-798` → `doSave { scope.launch { convertInquiryToProforma } }`); PI "Create LPO from this Proforma" (`ProformaScreens.kt:395+` `onCreateLpo` → save + `createLpoFromPi`); similarly list Duplicate buttons launch without disable.
- **Explanation:** the handlers launch coroutines and navigate on completion, but the button remains enabled during the async work (which includes full-store JSON persists). A double-tap (or impatient second tap while the first persist is running) performs the conversion twice, creating duplicate PIs/LPOs (and consuming two document numbers). `NewInquiryDialog` correctly guards with a `creating` flag (InquiryScreens ≈L305) — the pattern exists but wasn't applied here.
- **Reproduction:** PI editor → tap "Create LPO" twice quickly → two LPOs created from one PI.
- **Business impact:** duplicate purchase orders sent to suppliers — the expensive direction of error.
- **Recommended correction:** single-flight guards (disable + `creating` flag) on convert/create/duplicate actions; idempotency key (source document id + kind) in the store as a backstop.
- **Required regression test:** UI test double-tapping Create-LPO asserting exactly one LPO exists.

### DA-21 · MEDIUM · "Save to device" export can falsely report success, or silently do nothing
- **Location:** `ui/Common.kt:656` (`pendingBytes` in plain `remember`), L662-675 (SAF result callback).
- **Explanation:** two silent-failure paths: (a) if `contentResolver.openOutputStream(uri)` returns null, the `?.use{}` no-ops and the code still returns `true` → user sees "Saved <name>" although **nothing was written**; (b) if the process dies while the system picker is open (common: picker is a separate process; large PDF generation invites it), `pendingBytes` is lost, the callback receives a uri with null bytes, and the `if (uri != null && bytes != null)` guard swallows it with **no message at all** — the user believes the save happened.
- **Reproduction:** (a) save to a location whose provider returns a null stream; (b) start "Save PDF", background/kill the app in the picker, return → nothing saved, no feedback.
- **Business impact:** users believe documents are filed when they are not; audit exposure when the "saved" invoice can't be produced.
- **Recommended correction:** treat null stream as failure; persist pending export bytes to cacheDir (or regenerate on result) across process death; always message on every callback completion.
- **Required regression test:** unit test with a fake resolver returning null stream asserting failure message; process-death restore test for the pending-export flow.

### DA-22 · MEDIUM · XLSX import mangles formula cells (values silently dropped/coerced)
- **Location:** `core/Files.kt:278-331` (`parseSheet`): every `TEXT` event while inside a cell is appended to `cellText` (L≈300-302), including the `<f>` formula body, so `<c><f>A1+B1</f><v>1080</v></c>` yields `"A1+B11080"`; `raw.trim()` (L≈310) also strips meaningful leading/trailing spaces.
- **Explanation:** customer spreadsheets routinely store W/H/Qty as formulas (=SUM(...), =VLOOKUP(...)). Those cells import as garbage → `parseInt` → 0 → row skipped (dims) or qty coerced to 1 (DA-03) — silently wrong quantities with only a generic "N skipped" count that doesn't distinguish formula cells. Date-formatted cells similarly arrive as serial numbers.
- **Reproduction:** XLSX with `=1200` style formula cells in W1 → rows imported with wrong/skipped sizes.
- **Business impact:** wrong glass sizes quoted/cut from a customer's schedule.
- **Recommended correction:** when a `<f>` element is present, capture only the `<v>` text (ignore formula-body TEXT events); optionally report "formula cells read as cached values".
- **Required regression test:** XlsxIo test fixture with formula cells asserting numeric cached values import correctly.

### DA-23 · MEDIUM · Silent colour auto-match can cut the wrong glass; material keys are case/space-sensitive
- **Locations:** `ui/OptimizationScreen.kt:150-153` (piece colour silently replaced by the first stock of the same thickness); `optimize/Optimizer.kt:130,143` (`materialKey = "$thicknessMm|$color"` verbatim) and grouping L599-600.
- **Explanation:** pieces whose colour doesn't exactly match a stock key (blank, typo'd "cler", "Clear " trailing space, "CLEAR") are quietly re-coloured to the first same-thickness stock and then cut as that colour. The result summary does not flag that a substitution occurred. Conversely, two stocks differing only by colour case ("Clear" vs "clear") form separate material groups and never pool quota — surprising behaviour for users.
- **Reproduction:** stock = 6mm Bronze only; piece colour "Clear" (default manual entry) → run → piece placed on Bronze sheet with no warning in the summary.
- **Business impact:** wrong-colour production — expensive glass scrapped; customer rejection.
- **Recommended correction:** normalise keys (trim + case-fold) at grouping; surface substitutions in the result message ("2 pieces colour-matched to available stock"); require explicit confirmation when colour had to be invented.
- **Required regression test:** optimizer test: colour case variants group together; screen-level test asserting substitution is reported.

### DA-24 · LOW · Wrong summary label: "Tax (AED 5.0%)"
- **Location:** `ui/ProformaScreens.kt:866` — `SummaryMoneyRow("Tax (${currency} ${taxPercent}%)", …)` renders e.g. "Tax (AED 5.0%)" (currency *and* percent fused).
- **Impact:** cosmetic; undermines document polish. **Correction:** `"Tax (${docFmtPct(taxPercent)}%)"`. **Test:** snapshot/text assertion on the summary row.

### DA-25 · LOW · Version string hardcoded in three places (drift risk, currently in sync)
- **Locations:** `app/build.gradle.kts` (`versionName "1.8.0"`, code 9), `ui/AboutScreens.kt:60` (`APP_VERSION_LABEL = "1.8.0"`), `ui/HomeScreen.kt:159` (literal `"ProGlass v1.8.0 …"`).
- **Explanation:** `docs/PLAY_STORE.md` §6 remembers to bump `APP_VERSION_LABEL`, but the Home footer literal is not mentioned anywhere; a future bump will strand one of the three. The build already generates `BuildConfig.VERSION_NAME` (AGP default for app modules is off in AGP 8 unless enabled — verify) — better: read from `PackageManager`/`BuildConfig` at runtime.
- **Correction:** single source of truth (runtime package info). **Test:** lint/grep guard or a unit test comparing label to BuildConfig.

### DA-26 · MEDIUM · Documentation describes removed pricing features as if current (code/docs divergence)
- **Locations:** `docs/FORMULAS_AND_FORMATS.md` (Step 4 section lists basis/yield/margin formulas and desktop defaults immediately after stating the estimator was removed; Step 5 section describes `PricingCalc.effectiveRate`, "surcharge ≥ 4 SQM", "section base rate", and "rates come from Step 4/surcharge rules" on import — none of which exist in code: pricing is manual `Price × Total SQM` per `Calc.kt`/`Models.kt`); `README.md` (Step 5 bullet: "rates auto-fill from Step 4 (surcharge ≥ 4 SQM)"; Tests paragraph claims tests cover "SGU/DGU rate formulas (incl. the reference worked example 119.39), ≥4 SQM surcharge" — no such tests exist; see TEST_BASELINE).
- **Explanation:** a maintainer (or a future AI session) trusting these docs will "fix" code toward behaviour the product deliberately removed. If any of this text reaches the Play listing, it becomes a deceptive-binding risk.
- **Business impact:** maintenance wrong-turns; listing honesty risk.
- **Recommended correction:** rewrite the Step 4/5 sections to describe the manual-price system actually implemented; correct the README test-coverage claims; keep the desktop-reference formulas only in a clearly-marked historical appendix.
- **Required regression test:** none (docs), but add a docs-vs-code checklist item to the release checklist.

### DA-27 · LOW · Dead code and fragile state keys
- **Locations:** `optimize/Optimizer.kt:605-610` (`globalIndexByLocal` written, never read — remapping actually uses `indexed.getOrNull(local)`); `core/Files.kt` ≈L360 `first.forEachIndexed { _, _ -> }` no-op loop in `LineImport.fromRows`; `ui/Common.kt` ≈L465/L489 `IntField`/`DoubleField` key state by `label` only (`remember(label)`) — reused labels across rows can bleed text state on reorder (mitigated by the LaunchedEffect resync in most paths); `core/Store.kt` ≈L663 `parseSections` invents `listOf(SpecSection())` when the array is null/empty, masking corruption that might otherwise be detectable.
- **Impact:** confusion for maintainers; the remapping dead code invites a future "fix" that breaks index translation.
- **Correction:** delete dead code; key field state by entity id where a list is rendered.

### DA-28 · LOW · `isEmpty` ignores qty/price, so validation skips rows it should check
- **Location:** `model/Models.kt:67-68` (`isEmpty` = blank ref + all dims 0; qty/price not considered) used by `validateLines` (L362-376) to skip rows.
- **Explanation:** a row carrying only qty (e.g. 200,000) or only a price is "empty" and exempt from the qty ceiling check. Numerically harmless today (zero dims → zero SQM everywhere), but the validation contract is misleading.
- **Correction:** include qty/price in `isEmpty`, or validate qty regardless of emptiness.

### DA-29 · LOW · Heavy work inside composition (snapshot/export-rows/preview rebuilt per keystroke)
- **Locations:** `ProformaScreens.kt:325,341,379-380,440` (`snapshot()` ×3 + `PiCalc.metrics(snapshot())` + full `ProformaDocumentPreview` re-render on every keystroke in Summary); `InquiryScreens.kt:637-638` (`snapshot()` + `inquiryExportRows(...)` per recomposition); `HomeScreen.kt` totals recomputed over all PIs/lines per recomposition.
- **Explanation:** each is O(document) — trivial for tens of lines, but with 500-line documents typing lags and battery drains; the PI Summary preview is the worst offender (full document layout per keystroke).
- **Correction:** `remember` derived snapshot keyed on the underlying state lists; defer preview rendering off the composition hot path (see DA-19 correction, which removes the inline preview anyway).

### DA-30 · LOW · Accessibility/semantics gaps in custom controls
- **Locations:** `ClayDropdown` (`Common.kt` ≈L205-230: disabled `OutlinedTextField` inside clickable `Box` — TalkBack encounters a disabled text field; the Box carries no button semantics or state description); `SimpleDropdown` (Common ≈L1380+, clickable `Row` without role); `HomeScreen.kt` `BottomBarItem` (clickable `Column`, touch height ≈42dp < 48dp guideline, no selected/tab semantics); `GlassLineTable` header SQM/LM `metricMode` is per-table `remember` (Common ≈L935) — groups disagree on mode and rotation resets it.
- **Impact:** poor screen-reader experience; small touch targets on the primary nav. (Not a Play rejection ground by itself, but part of Android quality expectations.)
- **Correction:** use proper `ExposedDropdownMenuBox`/button semantics with announced value+state; ≥48dp targets; hoist `metricMode` to the owners so all groups share it.

### DA-31 · LOW · Lenient parsing everywhere masks corruption; schema `version` written but never read
- **Locations:** `Store.kt:383` (`root.put("version", 1)` — no reader), parse functions L546-782 (uniform `opt*` defaults); `Currencies.normalize` passes unknown codes through (`Models.kt` ≈L135-139); `PiStatuses.normalize` passes unknown statuses through (Models.kt ≈L23-27).
- **Explanation:** because nothing throws on unexpected shapes, DA-01's safety net almost never fires — instead, mistyped numbers become 0, unknown statuses/currencies propagate to PDFs, ids regenerate (breaking `companyId` links when blank), and a future format change has no migration hook (the version field is decorative). Silent mangling is worse than a loud failure for business records.
- **Correction:** read and branch on `version`; validate parsed essentials (ids, numbers) and route anomalies to the DA-01 quarantine path with per-record salvage; normalise unknown status/currency to known values with the original preserved in a note field if needed.

### DA-32 · HIGH · Play submission blockers: release signing not wired; targetSdk 35 deadline
- **Locations:** `app/build.gradle.kts` release block (minify/shrink on, **no `signingConfig`** — comment says "supply through environment/CI secrets" but no code reads them); `targetSdk = 35` (build.gradle.kts); `docs/PLAY_STORE.md` §1 (manual jarsigner flow) and §5/§8 ("Target API 35 satisfies the current Play target-API requirement").
- **Explanation:** (a) `./gradlew bundleRelease` today emits an **unsigned** bundle that Play will reject; the manual jarsigner fallback in the doc is error-prone and unverified (no CI ever builds release). (b) Play raises its minimum target API annually: API 35 was required for submissions from 31 Aug 2025; **API 36 (Android 16) is required for new apps/updates submitted after 31 Aug 2026** (verify the current date/threshold in Play Console at submission time — the repository's own timeframe is Dec 2026, i.e. already past that boundary). As written, a submission from this codebase would be rejected on target API alone. The doc's assurance is stale.
- **Business impact:** cannot submit until both are fixed; schedule risk.
- **Recommended correction:** wire signing via `keystore.properties`/env in Gradle (keystore gitignored already ✓), add a CI release workflow that builds a signed bundle with secrets; plan the API-36 upgrade (AGP/Kotlin/Compose refresh — see roadmap; DA-07 insets fix is a prerequisite since edge-to-edge is already enforced at 35 and stricter at 36).
- **Required regression test:** CI job `bundleRelease` (signed, with dummy CI key) succeeds and `bundletool`/apksigner verify passes.

---

## PART B — POTENTIAL RISKS & RECOMMENDATIONS (require runtime/device verification)

- **RB-01 · Optimizer runtime on large jobs.** `pack()` is O(pieces × openSheets × freeRects) per strategy, run up to 15× (5 strategies × 3 splits) when multi-start is on; the ≤2000/≤800 gates limit combos but a single-strategy run over ~100k pieces has no internal cancellation (`optimize()` never checks `ensureActive`; leaving the screen cancels the coroutine but the CPU-bound loop on `Dispatchers.Default` runs to completion). *Verify:* time runs at 2k/20k pieces on a low-end device; add cooperative cancellation + a hard expanded-piece cap (with DA-06).
- **RB-02 · Repeated expansion in multi-start.** `runGroup` re-expands pieces for every strategy×split combo (15 allocations of the expanded list). *Verify* with profiling; hoist expansion per group.
- **RB-03 · PDF export cost ×2.** Every document builder renders twice (page-count pass + final pass), and `PdfBuilder.paint()` allocates a `Paint`+`Typeface` per draw call. Large documents (500 lines) may take seconds; combined with DA-21's in-memory pending bytes this is the long pole of the Save flow. *Verify* timing; consider caching static paints and rendering once with a deferred footer patch-up (or accept and show progress).
- **RB-04 · `truncate()` is O(n²) on giant strings.** `Files.kt` ≈L605-610 decrements one char at a time re-measuring/copying; a pasted 100k-char Glass Ref (no UI length cap on ref fields) can hang PDF export. *Verify;* cap ref/notes lengths at entry and make truncation binary-search.
- **RB-05 · String-based `BasicTextField` cursor behaviour.** `CellTextField` (Common ≈L820-880) uses the `String` overload keyed by `remember(value)`; mid-string editing may jump the cursor on recomposition. *Verify on device;* migrate to `TextFieldValue` with selection preservation if repro'd.
- **RB-06 · Index-keyed table rows.** `key(globalIdx)` (Common.kt:1019) keys by list *index*; after deleting a row above, slots are reused by shifted lines (mitigated by `remember(value)` resync). Focused-row deletion edge cases (focus/cursor loss) are plausible. *Verify on device.*
- **RB-07 · Clay shadow overdraw in lists.** `GlassCard` (Common ≈L95-125) draws shadow+gradient+border per card; long LazyColumns on low-end GPUs may jank. *Verify* with GPU profiling; consider flat cards in lists.
- **RB-08 · Export cache growth.** `cacheDir/exports` (Files.kt:487) is never pruned; same-name exports overwrite, but distinct names accumulate until the OS evicts cache. Bounded impact; prune on start optional.
- **RB-09 · No fsync before rename.** `persistLocked` renames without `FileDescriptor.sync()`; on power loss some filesystems can surface an empty/partial file — feeding DA-01. Cheap to fix with the mutex work.
- **RB-10 · Android 16 (API 36) behaviour deltas** to verify during the DA-32 upgrade: predictive-back animations (current `BackHandler` still functions), large-screen orientation/resize rules (app uses `configChanges`, no orientation lock — should be fine), 16 KB page size (no native libs ✓), splash-screen API (unchanged). *Verify* via pre-launch report on API 36 images.

---

## 4. What is correct (verified positives)

- Atomic tmp+rename persistence intent (modulo DA-02 concurrency) and IO-dispatcher writes.
- Manual-pricing model is consistent end-to-end: no calculated glass rates anywhere; `Total Price = Total SQM × Price`; SQM/LM derived, never stored.
- Money/quantity rounding policy (2dp HALF_UP money; 3dp HALF_EVEN quantities; 0.5 m² floor after rounding) is implemented in one place (`Calc.kt`) and matches `docs/FORMULAS_AND_FORMATS.md`'s SQM rules.
- Charge template rates/units/sources in code match the documented list of 18 templates.
- FileProvider authority (`${applicationId}.fileprovider`) matches the runtime `packageName + ".fileprovider"` in both debug (.debug suffix) and release; `cache-path` scope is minimal.
- Manifest truly requests no permissions and no INTERNET; `allowBackup="false"`; adaptive + legacy icons at all densities; 512×512 store icon present in `assets/`.
- Optimizer core invariants (disjoint guillotine splits, kerf-from-remainder, quota accounting, conservation) hold by construction and are exercised by the existing tests (see TEST_BASELINE trace).
- Repository hygiene: keystores gitignored, `FAIL_ON_PROJECT_REPOS`, pinned Gradle distribution with `validateDistributionUrl`, versions centralised in `libs.versions.toml`.

---

## 5. Prioritised implementation roadmap (for approval — no code changes made in Phase 0)

**Phase 1 — Data safety (before any release):** DA-01 (backup + quarantine + salvage + user dialog), DA-02 (persist mutex + fsync + button debounce), DA-31 (read schema version; validate essentials), DA-15 (stocks-empty semantics), DA-03 (qty-0 preservation). *Acceptance:* corruption drills recover or quarantine with user notice; zero silent-loss paths remain.

**Phase 2 — Input & money integrity:** DA-04 (clamp discount/tax 0–100 in UI + validation + Calc + parsers), DA-17 (decimal field caps + finite guards), DA-06 (qty caps at entry/import + expanded-piece ceiling), DA-14 (high-water numbering + uniqueness validation), DA-28 (isEmpty semantics). *Acceptance:* fuzz-style field inputs (huge pastes, negative-equivalents, 150%) cannot crash or corrupt totals.

**Phase 3 — Import/export hardening:** DA-05 (streaming, size/entry caps on XLSX import), DA-22 (formula-cell `<v>` handling), DA-16 (CSV injection neutralisation), DA-21 (honest save results + process-death-proof pending exports), DA-18 (PDF panel pagination). *Acceptance:* zip-bomb fixture rejected gracefully; bomb-resistant formula CSV neutralised; 3-page terms PDF complete; save-to-device never false-positives.

**Phase 4 — Optimizer correctness:** DA-08 (true stage = split depth), DA-09 (remnant cuts), DA-23 (key normalisation + substitution reporting), RB-01/RB-02 (cancellation, expansion hoisting, timing budget). *Acceptance:* cut lists a cutting-table operator can execute as printed; timing stays bounded at 20k pieces on a low-end device.

**Phase 5 — UX data-loss prevention:** DA-10 (unsaved-changes guard), DA-11 (draft autosave/restore + saveable nav), DA-12/DA-13 (delete confirmations everywhere), DA-20 (single-flight create/convert). *Acceptance:* rotation, process-kill, and accidental-back drills lose no work silently.

**Phase 6 — Platform & Play readiness:** DA-07 (edge-to-edge insets), DA-32 (signing wired + CI release build; API-36/AGP/Kotlin refresh), DA-30 (a11y semantics + touch targets), DA-25 (single version source), DA-24 (label fix), CI: run `testDebugUnitTest` + `lint`, trigger on `main` as well as the session branch (see TEST_BASELINE/PLAY_STORE_GAP). *Acceptance:* clean signed AAB targeting current Play API level; green CI incl. tests/lint on main.

**Phase 7 — Truthfulness & dedup:** DA-26 (rewrite stale formula/README sections), DA-19 (preview = rendered PDF pages; delete duplicate preview renderers; fix identity claims), DA-29 (composition-path perf). *Acceptance:* every user-facing claim about documents matches generated output byte-for-byte at page level.

**Phase 8 — Test expansion** (detailed in TEST_BASELINE.md): store round-trip/corruption suite, Files (CSV/XLSX/PDF) suite, optimizer scoring/stage/remnant suite, validation-boundary suite, and the first instrumented UI tests for the DA-07/DA-10/DA-11/DA-12 flows.

*End of Phase 0 audit. Implementation awaits explicit approval.*
