# Optimization engine — desktop → Android port map

The Android engine lives in
[`optimize/Optimizer.kt`](../app/src/main/java/com/jubersaleem/proglass/optimize/Optimizer.kt)
and is a faithful mobile port of the reference desktop engine
(`Services/Optimization/*` in ProGlassAutomationADV). It is pure Kotlin
(no Android imports) so it is unit-tested on the JVM — see
[`OptEngineTest.kt`](../app/src/test/java/com/jubersaleem/proglass/OptEngineTest.kt).

## What was ported

| Desktop reference | Android (`Optimizer.kt`) |
|---|---|
| `MarginProfile.DefaultFor(thickness)` + `ThicknessBucket` | `MarginProfile.defaultFor()` — thin ≤6mm: 15mm edges, breakout 15, kerf 3 · medium 7–8mm: 30mm, breakout 30, kerf 3 · thick ≥9mm: LM/RM/BM 50mm, TM 0mm, breakout 50 (40 alternate), kerf 4 for ≥10mm |
| `StockSize` (Width/Height/Thickness/Color/MaxSheets) | `StockSpec` — same fields (+ optional cost/sheet) |
| `GuillotinePacker` free-rectangle splits with kerf from the remainder side | `GuillotinePacker.split()` — identical remainder maths; cuts recorded by the same splits that create free rectangles |
| `CutStep` (seq/axis/at/from/to/stage) | `CutStep` — same fields; stage cycles 1–3 during recording |
| Placement heuristics (best-fit search across open sheets) | Best-area-fit across all open sheets, tie-break by shorter leftover side; rotation considered per piece |
| `PlatePattern` (Yield, FillFirstPlate, FewestCuts, MinimiseStockChanges, RemnantFirst, BalancedSpread) | `PlatePattern` enum — same precedence: fewest unplaced → fewest sheets → pattern goal |
| Multi-strategy search (`OptimizationSearchGovernor`, Smart/Advanced/FillFirst/Partitioned packers) | Multi-start governor: 5 piece orderings (`SortStrategy`) × 3 split rules (`SplitRule`), capped for very large jobs; winner scored by the selected PlatePattern |
| Offcut/remnant reuse (`GuillotinePacker.OffcutReuse`, `DeriveLeftovers`) | Repair pass re-places unplaced pieces into remnants ≥ breakout before new stock; remnants reported with sizes |
| Sheet quotas (`MaxSheets`, 0 = unlimited) | Same semantics, enforced per stock |

## Deliberate mobile adaptations

- **Session persistence** (desktop DB sessions/feed) is replaced by the
  app-local JSON store; a run's inputs are the stock list + settings on the
  Optimization screen, results are exported as Excel/CSV/PDF.
- **Material grouping** is by `thickness|colour`; pieces imported from
  inquiries/proformas are auto-matched to a stock colour by thickness when
  they have no exact colour match (noted in the UI).
- Very large jobs (>2000 pieces) fall back to a single area-descending
  strategy to keep the phone responsive; progress is reported during search.

## Guarantees exercised by the unit tests

- No two placed pieces overlap; every piece stays inside its sheet.
- Conservation: placed + unplaced = total pieces, even when stock is capped.
- Oversized pieces are reported unplaced instead of being silently dropped.
- House margin buckets match the reference values exactly.
