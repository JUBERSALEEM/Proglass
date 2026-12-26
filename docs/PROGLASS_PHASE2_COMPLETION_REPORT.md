# ProGlass — Phase 2 Completion Report (Calculation and Input Safety)

**Phase:** 2 of 8 · **Findings:** DA-03, DA-04, DA-14, DA-15, DA-17, DA-28, DA-31
**Roadmap:** `docs/PROGLASS_MASTER_ENGINEERING_ROADMAP.md` · **Audit:** `docs/PROGLASS_PHASE0_FULL_AUDIT.md`

## Status — read this first

| Aspect | State |
|---|---|
| Code change | **IMPLEMENTED** (commit `19db2c3`) |
| Compile verification | **DONE** — CI `assembleDebug` SUCCESS (run 51991883926) |
| Unit-test execution | **DONE** — **59 tests executed, 59 passed, 0 failures/errors/skipped** (run 51991883850) |
| User approval of result | **PENDING** — Phase 2 status is VERIFIED, not APPROVED |
| Phase 3 | **NOT STARTED** — awaits explicit user approval |

Baseline at starting HEAD `94e981c` (dispatched before any edit): unit tests
**25/25 passed** (run 51991419792), debug build SUCCESS (run 51991422602). Phase 1
protections re-verified intact before editing (StoreFile engine, recovery dialogs,
atomic move, CI workflows unchanged in behaviour).

## SHAs

- **Starting HEAD:** `94e981c` (Phase 1 corrections evidence). During preparation the
  baseline build's bot commit `3c8d632` landed on origin; the Phase 2 commit was rebased
  onto it (original local commit `115e87b` was never pushed) — no pushed history rewritten.
- **Code commit:** `19db2c3` — "Phase 2: calculation and input safety (DA-03/04/14/15/17/28/31)".
- **Bot APK commit:** `50bf577` ([bot] dist APK, run 28, from CI run 51991883926).
- **This report:** lands in the following docs commit on `arena/a1b6aacc-proglass`.
- Root `ProGlass-debug.apk` refreshed from `dist/`: 17,270,325 bytes,
  md5 `988f5f705a752101e19ecc41b2687535` (untracked, as before).

## Findings addressed — root cause, correction, before/after

### DA-03 (HIGH) — quantity 0 silently resurrected to 1
- **Root cause:** two independent coercions `if (qty <= 0) 1`: `Store.parseLines`
  (reload) and `Files.LineImport.fromRows` (import). The UI's cleared-qty=0 semantics
  and the calculator (`SqmCalc.total` qty≤0→0) already treated 0 correctly.
- **Correction:** shared `InputSafety.qtyOnLoad` (preserve 0, negatives→0) used by both
  paths. Import rows with qty 0 are now skipped *explicitly and counted* (existing
  skip counter), never imported as qty 1. No stored record is altered: writers always
  wrote qty verbatim; only the reader changed.
- **Before/after:** clear Qty → save → relaunch: was 1 again, now stays blank (0).
  Spreadsheet row with blank Qty: was qty 1 fabricating SQM/money, now skipped+counted.

### DA-04 (HIGH) — discount/tax % unbounded, negative customer totals
- **Root cause:** `PiCalc.totals` applied raw percentages; UI fields unbounded;
  `validateProforma` checked only customer/project/lines. The default-tax setter was
  clamped, per-document percents were not.
- **Correction (three layers, reject-don't-clamp at entry):**
  1. `ValidationLimits` now errors unless discount & tax are finite and within 0–100%
     (clear message at save in PI and LPO editors; LPO gained a shared `validateLpo`).
  2. Charge rates/quantity overrides/custom amounts likewise validated finite ≥ 0.
  3. `PiCalc.totals`/`chargeAmount`/`otherChargesTotal` sanitise via `InputSafety`
     (`percentForCalc`, `nonNegativeFiniteOrZero`) purely as a legacy-display safety net
     so a pre-existing stored 150% can never render a negative total. Stored records are
     **not** rewritten on load; the user fixes the value and the next save persists the
     correction.
- **Before/after:** Discount 120% → negative taxable/grand total on screen, Excel and PDF.
  Now: save is blocked with "Discount must be between 0.0% and 100.0%."; a legacy 150%
  record displays discount=100% (taxable 0, grand 0), never negative. Discount exactly
  100% remains legitimate (zero total).

### DA-14 (MEDIUM) — duplicate / reused document numbers
- **Root cause:** numbering was max(existing)+1 computed from current documents only;
  free-text number fields were never uniqueness-checked.
- **Correction:** persisted per-(prefix,year) high-water marks (`numberSeq` in the store
  file, `DocNumbers` allocator): allocation is max(high-water, max-existing)+1, so
  deleting the highest document can never free its number, and manually typed numbers
  are honoured. Legacy files without the counter derive it from existing numbers on load.
  Uniqueness is a blocking validation error in all three editors (self excluded,
  trimmed/case-insensitive) plus a defensive `require` in `saveInquiry/saveProforma/saveLpo`.
  Auto-assignment paths (create/duplicate/convert/LPO-from-PI) route through the same
  allocator. Pre-existing duplicate numbers in old data surface as a validation error on
  next save of either document, prompting a renumber — no silent rewriting.
- **Before/after:** create 001, 002 → delete 002 → create: was 002 again, now 003.

### DA-15 (MEDIUM) — deleted stock sheets resurrect on restart
- **Root cause:** `if (stocks.isEmpty()) stocks = defaultStocks()` on every load made
  "user deleted all" indistinguishable from "never initialised".
- **Correction:** `InputSafety.stocksOnLoad`: a present `"stocks"` key is respected even
  when empty; factory defaults seed only when the key is absent. Fresh installs still
  get defaults via `seedDefaults`.
- **Before/after:** delete all stocks → restart: was 5 defaults back, now stays empty.

### DA-17 (MEDIUM) — unbounded decimal fields → Infinity → crash
- **Root cause:** `DoubleField` had no length cap and accepted multiple dots; a ~400-digit
  paste parses to `Infinity`, and `Money.round(Infinity)` threw `NumberFormatException`
  on recomposition (crash loop, draft lost).
- **Correction:** shared `InputSafety.isAcceptableDecimalText` (≤12 chars, ≤1 dot) and
  `parseFiniteDouble` guard the field and the table decimal cells — invalid pastes are
  rejected wholesale, non-finite values never enter the model. Defence in depth:
  `Money.round`/`SqmCalc.round3`/`fmt3` coerce non-finite to 0 instead of throwing.
  Also fixed adjacent integer-overflow spots found in audit: `SqmCalc.linearMeters`
  now sums in Long (negative perimeter factors contribute 0), and
  `StockSheet.areaSqm` multiplies in Double.
- **Before/after:** paste 400 nines into Discount %: was deterministic crash; now the
  paste is ignored (field unchanged) and even a hostile stored ∞ renders as 0.00.

### DA-28 (LOW) — `isEmpty` ignored qty/price, validation skipped rows
- **Root cause:** `GlassLine.isEmpty` looked only at ref+dims; `validateLines` skipped
  "empty" rows entirely, so a qty-only row (e.g. 200,000) escaped the ceiling check and
  price was never validated at all.
- **Correction:** `isEmpty` now also requires qty=0 and price=0.0; `validateLines` adds
  price validation (finite, ≥ 0; zero = not entered, allowed). Fully blank rows are
  still skipped exactly as before.
- **Before/after:** row with only qty=200,000: was silently accepted, now blocked with
  the quantity-ceiling error. Row with only price=-5: was accepted, now blocked.

### DA-31 (LOW) — lenient parsing masked corruption; schema version never read
- **Root cause:** `version` was written (1) but never read; every section was read with
  `opt*` defaults, so wrong-typed sections read as empty (silent data loss) and blank
  document ids were silently regenerated, breaking links.
- **Correction (essentials scope):** `applyRoot` now (a) gates on schema version via
  `InputSafety.requireSupportedSchemaVersion` (missing = legacy v1 OK; anything else
  unsupported throws into the Phase 1 backup→quarantine recovery), (b) strictly requires
  array/object types for the six sections (`requiredArray`/`requiredObject`), and
  (c) requires ids on identity-bearing records (inquiries, proformas, LPOs, companies,
  stocks) via `requireId`. Glass-line/section ids keep lenient regeneration (internal
  only; every app writer always wrote them) — a deliberate, documented choice.
- **Before/after:** a store with `"inquiries": 42` previously loaded as an empty inquiry
  list (silent wipe); now it routes to backup recovery/quarantine with the user warning.

## Files changed (code commit 19db2c3)

| File | Change |
|---|---|
| `core/InputSafety.kt` | **NEW** — pure shared rules: qty-on-load, percent/amount sanitising for calc, stocks-on-load, schema-version gate, finite decimal parsing/text acceptance |
| `core/DocNumbers.kt` | **NEW** — pure numbering: format/parse/seqOf/nextSeq (high-water), legacy derivation, duplicate detection |
| `model/Models.kt` | `isEmpty` includes qty/price; `StockSheet.areaSqm` Double math; `ValidationLimits` gains percent bounds (0–100), price + charge validation, document-number uniqueness, `validateLpo` |
| `core/Calc.kt` | `Money.round`/`round3`/`fmt3` non-finite-safe; `linearMeters` Long sum + factor ≥ 0; manual price, charge rate/qty/amount and discount/tax sanitised for calculation (legacy net only) |
| `core/Store.kt` | qty-0 preserved in `parseLines`; `applyRoot` version gate + strict sections + stocks semantics + `numberSeq` restore/bump; `nextNumber` high-water allocation; uniqueness `require` in saves; `numberSeq` persisted; strict ids in 5 parsers |
| `core/Files.kt` | import qty via `qtyOnLoad` (blank/0 → counted skip, never 1) |
| `ui/Common.kt` | `DoubleField` length/dot/finite guards via `InputSafety`; `formatDouble` non-finite-safe; table decimal cells reject second dot |
| `ui/InquiryScreens.kt` / `ui/ProformaScreens.kt` | all validation call sites pass existing document numbers for uniqueness |
| `ui/LpoScreens.kt` | `doSave` now uses shared `validateLpo` (supplier, percents, charges, lines, uniqueness) instead of supplier-only check |
| `app/src/test/java/proglass/InputSafetyTest.kt` | **NEW** — 34 regression tests |

Explicitly untouched: pricing model (manual per-row price, templates, SQM/LM formulas and
rounding modes), PDF/Excel builders (they already share `PiCalc`/`LineCalc` — verified by
usage grep, §3D consistency is by construction), optimizer (Phase 4), import/export
security (Phase 3), Phase 1 persistence/recovery machinery.

## Tests added and executed

New `InputSafetyTest` (34 tests), grouped by finding: DA-03 qty preservation + qty-0
metrics/pieces/zero-contribution; DA-04 discount 100/150-legacy, tax 0/100/250-legacy,
negative/NaN/Infinity percents, validator accept/reject boundaries, charge validation,
recalculation after edit (exact 945.00 → 840.00); DA-14 delete-then-create non-reuse,
manual-number honouring, parse/seq edge cases, legacy high-water derivation, duplicate
detection + validator blocking; DA-15 explicit-empty vs absent-key; DA-17 Money/round3
non-finite coercion, 400-digit/multi-dot parse rejection, text acceptance caps, price
validation; DA-28 qty-only/price-only row validation, blank-row skip preserved; DA-31
version gate (missing/1/1.0 ok; 2/0/"1"/null/1.5 rejected); §3C overflow
(`linearMeters(Int.MAX_VALUE,…)`, `StockSheet` 100000×100000 area), HALF_UP/HALF_EVEN
rounding discriminators, large-value exactness (panel 400.0, ₹1,800,000.00 line),
negative dims/qty safety, legacy negative charge neutralisation.

**Executed totals (CI JSON/JUnit XML): baseline 25/25 → after Phase 2: 59/59**
(CalcTest 5, OptEngineTest 6, StoreFileTest 14, InputSafetyTest 34;
failures=0 errors=0 skipped=0). Pre-existing tests were not modified, weakened or deleted;
none encoded the defective behaviours.

## CI evidence

- Unit tests: run **51991883850** SUCCESS — https://github.com/JUBERSALEEM/Proglass/actions/runs/51991883850
  (annotation: `tests=59 failures=0 errors=0 skipped=0`; reports uploaded as artifact `unit-test-reports`).
- Debug build: run **51991883926** SUCCESS — https://github.com/JUBERSALEEM/Proglass/actions/runs/51991883926
  (bot published dist APK as `50bf577`).
- Baseline (starting HEAD `94e981c`): unit run 51991419792 (25/25), build run 51991422602 SUCCESS.

## Remaining limitations and unverified behaviour

1. **No physical-device verification** (sandbox has no JDK/SDK/device): dialog text,
   field-filter feel, and on-device recomposition behaviour are compile-verified and
   logic-tested at JVM level only (Rule 7).
2. **org.json-bound paths are logic-tested via pure helpers, not end-to-end JSON tests**
   (unit-test classpath stubs `org.json`): `parseLines` qty preservation, section-type
   strictness, `requireId`, and high-water restore are verified by the extracted pure
   rules (`qtyOnLoad`, `DocNumbers`, version gate) plus code inspection; writers were
   verified to emit ids/qty verbatim. A future instrumented test could close this gap.
3. **Import quantity ceiling not capped here** (a hostile qty of `Int.MAX_VALUE` imports
   as-is): that is DA-06, owned by Phase 4 per the roadmap dependency note. Calculation
   stays finite-safe meanwhile (Double math, Money guards).
4. **DA-31 remainder:** scalar `opt*` leniency for names/dates and the `normalize()`
   pass-through for unknown Pi statuses/currencies are unchanged (altering them could
   rewrite historical display values). Recommendation: disposition in Phase 7
   (documentation/product consistency) or accept as documented limitation.
5. Percent/price/charge calc sanitising is a *display* safety net for legacy records:
   a stored 150% discount shows effective 100% until the user edits and saves (at which
   point validation forces a corrected value). Stored bytes are never silently rewritten.
6. Rounding modes (Money HALF_UP 2dp, quantities HALF_EVEN 3dp) and all established
   formulas were preserved exactly; displayed-vs-total consistency follows from the
   single shared `PiCalc`/`LineCalc` engine used by UI, PDF and Excel.

## Approval status

- Phase 2 execution: **user-authorised** (this phase only).
- Phase 2 result: **VERIFIED** (above), **APPROVED pending user review**.
- **Phase 3 NOT STARTED.** No Phase 3+ work has begun.
