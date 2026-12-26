# Formulas & file formats (reference Steps 4–6)

All formulas below are ported from the reference desktop app
(`ProGlassAutomationADV`, proforma wizard Steps 4, 5, 6 only) and implemented
in [`core/Calc.kt`](../app/src/main/java/proglass/core/Calc.kt).

## Money & SQM rules

- **Money:** rounded to 2 decimals, half away from zero (`MoneyRounding`).
- **Panel SQM:** `max(0.5, round3(W × H / 1,000,000))` — the 0.5 m² minimum
  billable floor (`SqmCalculator`). Invalid/zero sizes give 0.
- **Total SQM:** `round3(panel SQM × Qty)`.
- **Linear metres (LM):** `round3((W + H) / 1000 × perimeterFactor × Qty)`, factor default 2.

## Step 4 — Spec generator (no price calculation)

The desktop reference's Step 4 per-SQM pricing estimator has been **removed by design**: Step 4 only builds the pane specification (SGU/DGU/LAM/DGU+LAM) and generates the spec label. Prices are typed manually per row in Step 5 (`Price` per SQM; `Total Price = Total SQM × Price`), and Step 6 charges are manual-rate inputs. The reference formulas historically documented here (basis × (1+margin%), surcharge ≥ 4 SQM, yield fallback) no longer exist in the app.

Cost basis first, then `rate = basis × (1 + margin%)`. Yield ≤ 0 falls back to 1.0 with a visible warning (reference BUG-40/41 behaviour).

| Build | Basis per SQM |
|---|---|
| SGU | `basePrice / yield + cutting + tempering` |
| DGU | `(outer + inner) / yield + spacer` |
| LAM | `(outer + inner) / yield + PVB + cutting + tempering` |
| DGU+LAM | `(outer + lamOuter + lamInner) / yield + cutting + tempering + interlayer + spacer` |

Desktop defaults preserved: SGU base 46, cutting 15, tempering 25, yield 0.85, margin 15% · LAM outer/inner 46, PVB 80, cutting 15+15, tempering 25+25, yield 0.85, margin 15% · DGU+LAM laminated panes 25 each.

Worked example (reference): 25 + 25 over yield 0.85 + spacer 45 → basis 103.82 → ×1.15 = **119.39**.

## Step 5 — Dimension grid (`LineCalc`, `PricingCalc.effectiveRate`)

- Row fields: `GlassRef, W1, H1, W2, H2, Qty` (mm / pieces), plus pane-2 SQM/LM when W2/H2 are present.
- Row rate: manual row rate if typed, otherwise the section base rate (Step 4 estimate, or the section's manual base-rate override). **Panels ≥ 4 SQM use the surcharge rate** `base × (1 + surcharge%)`.
- Row value: `round2(Total SQM (pane 1) × effective rate)` — the Step 4 rate already prices the whole build, exactly like the desktop grid.
- Sections from Step 4 become Step 5 spec groups 1:1; each group carries its own perimeter factor and surcharge %.

## Step 6 — Other charges (`PiCalc`)

Predefined templates ported 1:1 (names/units/default rates/sources) from the
reference `PredefinedChargeTemplates`: Argon Gas (45/SQM), Silicon bed (6/lm
or /SQM), Overlap (6), Shutter Bonding (25/lm), Mitring (30/lm), Polish (6/lm),
Polish matched laminate 2× (6/lm), Cutout (50/pc), Holes (15/pc),
Sandblasting (45/SQM), Edge Grinding (4/lm), Countersunk Holes (25/pc),
Fan Holes (35/pc), Delivery (150/trip, quantity always 1), U-Insert (10/SQM) —
plus **Wastage** as % of glass value and free-form **custom charges**.

Quantity sources (live from Step 5): `SQM1`, `SQM_BOTH`, `LM1`, `LM_BOTH`,
`PIECES`, `PERCENT` (glass value), `FLAT` (1). Any quantity can be overridden
per invoice. Amounts round to 2 decimals; the Step 6 total feeds the invoice
subtotal before discount and tax.

## File formats

### Inquiry (no prices anywhere)

| Direction | Format | Columns |
|---|---|---|
| Export Excel/CSV | `.xlsx` / `.csv` | `GlassRef, W1, H1, W2, H2, Qty, SQM, Total SQM` (+ TOTAL row) |
| Export PDF | `.pdf` | Inquiry header + sizes table + total pieces / total SQM |
| **Import** Excel/CSV | `.xlsx` / `.csv` | **Only `GlassRef, W1, H1, W2, H2, Qty` are read.** SQM/Total SQM columns in the file are ignored — both are recalculated on-device exactly like manual rows. A header row with known aliases (W1/Width, Qty/Quantity/Nos…) is detected and skipped; otherwise columns are positional. Invalid rows are counted and skipped. |

### Proforma invoice

- **Excel:** workbook with `Items`, `Charges`, `Summary` sheets.
- **CSV:** the full item grid (spec group, sizes, SQM/SQM2/LM inputs, rate, value).
- **PDF:** professional A4 document — letterhead + reference box, client/project cards, specification tables with subtotals, grand spec band, Step 6 charges panel, financial waterfall, terms and signature cards (same layout as the on-screen A4 preview).
- **Import** (per spec group): same size-only rule as inquiries; rates come from Step 4/surcharge rules.

### Optimization

- **Excel:** `Placements` (sheet, stock, piece, X/Y, W/H, rotated, utilisation), `CutList` (sheet, seq, stage, axis, at, span), `Summary`.
- **CSV:** placements table. **PDF:** summary + per-sheet piece & cut lists + unplaced pieces.

All files are generated/sharing-ready under the hood with platform APIs only
(OOXML ZIP/XML for `.xlsx`, RFC-4180-style CSV, `PdfDocument` for PDF) — no
paid document SDK is used at any point.
