# ProGlass — Phase 0 Test Baseline

## 1. Execution status (read first)

**No tests were executed during Phase 0.** This sandbox contains no JDK and no
Android SDK (verified: `java`/`javac` not found, `/usr/lib/jvm` absent,
`ANDROID_HOME`/`ANDROID_SDK_ROOT` unset), and Phase 0 forbade installing
dependencies or changing SDK configuration. Every verdict below is therefore a
**static inventory + manual trace** against the code as written — a prediction,
not a run. CI evidence is limited to the GitHub Actions history visible in the
repository (debug-APK builds green); as detailed in §4, CI has never run the
unit tests, so their current pass/fail state in the real toolchain is
**unknown** and must be established as the first implementation-phase action
(`./gradlew testDebugUnitTest` on a JDK 17 + SDK 35 machine).

## 2. What exists — complete inventory

Two JVM unit-test classes, **11 tests total**, both under `app/src/test/java/proglass/`.
There is **no `androidTest` source set** (no instrumented, UI, screenshot, or
migration tests), no `testOptions` configuration, and no lint baseline.

### CalcTest.kt (5 tests)

| # | Test | Asserts | Static trace |
|---|------|---------|--------------|
| 1 | `panelSqmAppliesHalfSqmFloor` | 1000×400 → 0.5 (floor); 1200×1500 → 1.8; 0×1500 → 0.0; total(1200,1500,10) = 18.0 | ✅ traces clean (`SqmCalc.panel/total`, Calc.kt) |
| 2 | `lineMetricsLmAndTotals` | sqm1 1.8, totalSqm 18.0, lm1 54.0 for 1200×1500×10, factor 2 | ✅ (2700/1000×2×10 = 54.0) |
| 3 | `manualPricingIsTotalSqmTimesPrice` | 18.0 SQM × 100 = 1800.0; price 0 → 0.0 | ✅ (`ManualPricing.lineValue`) |
| 4 | `specLabelGeneratedFromBuilds` | SGU "6mm Clear FT"; DGU +12mm ASP + Bronze; Warm Edge 16mm; LAM blank finishes; manual override wins | ✅ traces clean (`SpecSection.generatedSpecLabel`, Models.kt) |
| 5 | `wastageChargeIsPercentOfGlassValue` | WASTAGE 7.5 % of glass 1000 = 75.0 | ✅ (`PiCalc.chargeAmount`, PERCENT_GLASS branch) |

### OptEngineTest.kt (6 tests)

| # | Test | Asserts | Static trace |
|---|------|---------|--------------|
| 1 | `houseMarginBucketsMatchReference` | thin/medium/thick margin+kerf+breakout values; 7mm rounds up to medium | ✅ (`MarginProfile.defaultFor`) |
| 2 | `packsFourPanelsOnOneSheet` | 4× 1000×1000 on 3300×2250, 0 unplaced, cut steps non-empty | ✅ hand-traced placement sequence lands all 4 on one sheet |
| 3 | `conservationWhenStockIsLimited` | 6× 2000×1500, maxSheets 1 → placed+unplaced = 6, unplaced > 0, 1 sheet | ✅ traces (1 placed, 5 unplaced expected) |
| 4 | `rotationAllowsTallPiece` | 300×3200 fits only rotated | ✅ (usable 3270×2220) |
| 5 | `oversizedPieceIsReportedUnplaced` | 4000×1000 on 3300 sheet → 2 unplaced, 0 placed | ✅ |
| 6 | `noOverlapInvariant` | pairwise non-overlap + in-bounds across all sheets (multi-start on), conservation | ⚠️ plausible by construction (disjoint guillotine splits; remnant repair offsets verified by reading) — **not fully hand-traced across all 15 strategy combos** |

**Trace summary:** 10 of 11 tests are predicted to pass as written; test 6 is
highly likely to pass but was not exhaustively traced. This prediction must be
confirmed by an actual run in Phase 1 — the value of the existing suite is real
but currently unverified by automation (§4).

## 3. Coverage map — what is NOT tested

| Subsystem | Existing coverage | Gap |
|---|---|---|
| `SqmCalc` / money rounding | floor, totals, LM (3 cases) | HALF_EVEN boundary cases (x.xxx5), huge dims, qty 0/negative, NaN/Infinity safety (DA-17) |
| `PiCalc` charges/totals | wastage % only | discount/tax computation (incl. >100 % — DA-04), qtyOverride, DELIVERY=1, PERCENT sourceKey edge, disabled charges, custom charges, multi-section metrics |
| Manual pricing | 2 cases | rounding of lineValue (x.xx5), price 0 with valid dims |
| `SpecSection` labels | 5 cases | DGU+LAM full label, custom spacer types (SS/TPS/Foam print forms), blank colour/thickness 0 |
| `ValidationLimits` | none | negative/oversize dims, qty ceiling, missing customer/project (DA-04, DA-28) |
| `AppStore` persistence | **none** | JSON round-trip (all entities), legacy migrations (rateOverride→price, legacy spec strings), corrupt-file behaviour (DA-01), concurrent persists (DA-02), qty-0 round-trip (DA-03), numbering reuse (DA-14), empty-stocks (DA-15), dangling companyId after delete |
| `CsvIo` | **none** | quoting round-trip, BOM, embedded newlines/quotes, formula-injection output (DA-16) |
| `XlsxIo` read | **none** | shared strings (incl. rich-text runs), inline strings, formula cells (DA-22), missing ref attributes, multi-sheet target resolution, zip-bomb guard (DA-05) |
| `XlsxIo` write | **none** | valid OOXML structure, header style, sheet-name sanitisation, non-finite numbers |
| `LineImport` | **none** | header-alias detection, qty blank→1 defect (DA-03), oversize skip counting, column-missing behaviour |
| PDF builders | **none** | page breaks, totals vs PiCalc parity, long-terms pagination (DA-18), footer page counts |
| Optimizer strategies | 1 multi-start invariant test | PlatePattern scoring precedence (each goal), SplitRule variants, custom margins override, quota across groups, remnant repair correctness (DA-09), stage numbering (DA-08), colour grouping/normalisation (DA-23), expanded-piece ceiling (DA-06), performance envelope (RB-01) |
| UI (all screens) | **none** | save validation popups, delete confirmations (DA-12/13), unsaved-changes guard (DA-10), process-death restore (DA-11), edge-to-edge layout (DA-07), double-tap guards (DA-20), export save-result honesty (DA-21) |

## 4. CI test execution — the critical gap

`.github/workflows/build-apk.yml` runs **only** `./gradlew assembleDebug`.
`testDebugUnitTest` and `lint` are never invoked in automation, and the workflow
triggers only on the session branch (`arena/a1b6aacc-proglass`), not on `main`.
Consequences:

- The 11 existing tests may already be broken or stale without anyone knowing
  (the most recent test-relevant change history cannot be verified from CI).
- `README.md`'s claim that tests cover "SGU/DGU rate formulas (incl. worked
  example 119.39), ≥4 SQM surcharge" is **false** — no such tests or formulas
  exist in the current code (see FULL_AUDIT DA-26). The suite that does exist
  covers the *current* manual-pricing rules correctly.
- Every future refactor (notably the Phase 1–6 roadmap) currently lands with
  compile-only verification.

**Baseline remediation (Phase 1, first task):** run `./gradlew
testDebugUnitTest` locally/CI and record the true result; add the test + lint
steps to the workflow; add `main` to triggers; remove the `|| true` failure
masking around sdkmanager install.

## 5. Recommended test additions, mapped to audit findings

Priority order follows the roadmap in `PROGLASS_PHASE0_FULL_AUDIT.md` §5.

| Finding | Test to add | Type |
|---|---|---|
| DA-01/DA-31 | Corrupt/truncated/wrong-shape JSON → backup recovery or quarantine; valid records salvaged | JVM (needs file seam) or Robolectric |
| DA-02 | N parallel saves → final file parses, all records present | JVM/instrumented |
| DA-03 | qty 0 round-trips as 0; blank-qty import row → 0 or counted skip (never 1) | JVM |
| DA-04 | discount 100 → taxable 0; discount 150 → validation error/clamp; tax boundaries | JVM |
| DA-05 | Oversized/bomb XLSX fixture → guarded rejection, no OOM | JVM/instrumented |
| DA-06 | Piece qty 10⁷ → rejected before expansion; import qty cap | JVM |
| DA-08 | Stage sequence equals split-tree depths per sheet | JVM |
| DA-09 | Remnant sheets carry no parent cuts; totalCutSteps exact | JVM |
| DA-14 | Delete-highest-then-create → number not reused; duplicate number rejected | JVM |
| DA-15 | Persisted empty stocks survive reload | JVM |
| DA-16 | Dangerous-leading-char cells escaped; parse round-trip literal | JVM |
| DA-17 | `Money.round(±Infinity/NaN)` total; decimal field length cap | JVM + UI |
| DA-18 | Long-terms PDF contains final line; page count ≥ 2 | JVM (bounds via PdfDocument) or screenshot |
| DA-19 | Preview pixels ≡ PDF page pixels for fixture doc | Screenshot/instrumented |
| DA-22 | Formula-cell XLSX imports cached `<v>` values | JVM |
| DA-23 | Colour case/space variants group; substitution surfaced | JVM + UI |
| DA-07 | Bottom bar bounds exclude nav inset (API 35) | Instrumented/screenshot |
| DA-10/DA-11 | Edit→Back prompts when dirty; kill/recreate restores draft | Instrumented |
| DA-12/DA-13 | Delete requires confirmation (list + spec-remove) | Instrumented |
| DA-20 | Double-tap Create-LPO → exactly one LPO | Instrumented |
| DA-21 | Null-stream save → failure message; picker process-death → still saves | Instrumented |
| RB-01 | 20k-piece optimization completes within budget / cancellable | JVM benchmark |

## 6. Baseline verdict

- **Present:** 11 JVM unit tests over Calc + optimizer invariants; statically
  traced as (very likely) passing, **never executed in CI or in this audit**.
- **Absent:** persistence, file-format, validation-boundary, PDF, and all UI
  testing; any CI test/lint execution; any instrumented coverage.
- **Divergent:** README's description of test coverage does not match the suite.
- **Phase 1 entry criterion:** a recorded green `./gradlew testDebugUnitTest`
  run (plus lint) on JDK 17 / SDK 35, after which the additions in §5 land
  alongside their fixes, finding by finding.
