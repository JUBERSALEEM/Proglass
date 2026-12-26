# ProGlass — Android App

**Glass industry companion app: customer inquiries, proforma invoices (Steps 4–6), and a ported 2D cutting-optimization engine — native Kotlin / Jetpack Compose, fully offline, free stack only, ready to publish on Google Play.**

Package: `com.proglass` · Min Android 8.0 (API 26) · Target Android 15 (API 35) · No permissions, no internet, no ads, no tracking.

![ProGlass icon](assets/icon-512.png)

## Features

### 🏭 Inquiry
- Customer / project / salesman / prepared-by / priority / status lifecycle (Received → Prepared → Sent → Confirmed / Hold / Cancelled)
- Glass-size lines (GlassRef, W1, H1, W2, H2, Qty) — **no pricing, by design**
- SQM & Total SQM auto-calculated with the 0.5 m² billable floor
- **Excel/CSV export columns exactly:** `GlassRef, W1, H1, W2, H2, Qty, SQM, Total SQM`
- **Excel/CSV import reads only** `GlassRef, W1, H1, W2, H2, Qty` — SQM columns in the file are ignored and recalculated, exactly like manual rows
- PDF export, duplicate, delete, and one-tap **Convert to Proforma Invoice**
- **Quick-create dialog** ("Create & Enter Glass") opens the glass-line entry view: compact, horizontally scrollable glass table per specification (Glass Ref, W1, H1, W2, H2, Qty + auto SQM/LM columns) so maximum rows stay visible on mobile
- **Bulk add rows:** "+N rows" asks for a count (e.g. 25 → OK) and generates that many empty rows under the specification
- **SQM/LM header dropdown:** tap the SQM column header to switch between SQM columns (SQM · TOTAL SQM from W1×H1, SQM2 · TOTAL SQM2 from W2×H2) and LM columns (LM1 · LM2); dimension fields stay empty until typed; document preview opens as a PDF-style popup ("Open Preview") and **Export/Share is a popup menu** (share/save × Excel/CSV/PDF)

### 🧾 Proforma Invoice (from reference Steps 4, 5, 6)
- **Step 4 — Spec generator (also duplicated inside Inquiry specs):** SGU / DGU / LAM / DGU+LAM sections with **separate **editable dropdown** fields (pick from the catalogue or type any value)** — thickness (3/4/5/6/8/10/12/15/19/25 mm), colour, finish per pane, and a separate spacer section (size + type dropdowns: Normal (Silver) — printed as ASP — Black ASP, Warm Edge, DPS, Stainless Steel (SS), TPS, Foam (Super Spacer); finishes: Annealed, Heat Strengthened (Half Temper), FT (Full Temper), Heat Soak Tested). Builds generate the specification label printed on the A4 document. **No per-SQM price calculation anywhere** — Price per SQM is entered manually on each Step 5 row.
- **Two separate themes (About → Defaults):** *Business* (flat professional) and *Clay* (claymorphism) — never mixed — in a rich glass-blue palette, with a floating Android-style bottom menu (Home · Inquiries · Proforma · Companies · Cut Opt) and a centred hero home screen; plus a currency picker (INR ₹, USD $, EUR €, AED, GBP …) used across the app.
- **Step 5 — Dimension grid:** spec groups synced 1:1 with Step 4 sections; GlassRef/W1/H1/W2/H2/Qty with live SQM, Total SQM, LM and Value; rates auto-fill from Step 4 (surcharge ≥ 4 SQM), per-row manual override; size import per group
- **Step 6 — Other charges:** all 17 reference predefined templates (Argon, Silicon bed, Overlap, Polish, Holes, Sandblasting, Delivery, U-Insert…) driven live by Step 5 metrics (SQM/LM/pieces), quantity overrides, **wastage %**, custom charges, Advanced auto-suggest
- Discount + tax, status workflow (Draft → Sent → Approved/Rejected/Expired/Cancelled), linked-inquiry tracking
- **Export Excel (.xlsx, 3 sheets) / CSV / PDF**, share or save via the system picker

### ✂️ Cutting Optimization (complete engine port)
Ported from the desktop `GuillotinePacker` family — see [docs/OPTIMIZATION_ENGINE.md](docs/OPTIMIZATION_ENGINE.md):
- House margin profiles by thickness (≤6mm: 15mm · 7–8mm: 30mm · ≥9mm: 50/50/0/50), kerf 3–4mm, min breakout
- Guillotine free-rectangle packing with rotation, best-fit placement, 3 split rules
- Multi-strategy search (5 orderings × 3 splits) scored by PlatePattern goals: Yield, FillFirstPlate, FewestCuts, MinimiseStockChanges, RemnantFirst, BalancedSpread
- Stock quotas per sheet size, remnant reuse repair pass, recorded cut steps (axis/position/span/stage), sheet utilisation, waste accounting
- Pieces can be typed manually or pulled from any Inquiry/Proforma; visual sheet preview; export placements + cut list (Excel/CSV/PDF)

### ℹ️ About, Terms & Privacy (Play-ready legal)
- Stylish **animated launch splash** (converging glass panes) + Android 12 system splash, custom adaptive launcher icon + density PNGs
- **About page** with version, defaults (currency/tax), and open-source licences
- First-run **Terms & Conditions acceptance gate**; in-app Terms, Privacy Policy and licence screens (mirrored in `docs/` for the store URL)

## Tech stack (100% free)

| Layer | Choice |
|---|---|
| Language / UI | Kotlin 2.0.21 · Jetpack Compose (Material 3) · single activity |
| Build | AGP 8.7.3 · Gradle 8.9 (wrapper included) · JDK 17 |
| Storage | On-device JSON store in the app sandbox (atomic writes) — no backend, no account |
| Excel | Hand-written OOXML (.xlsx) writer + platform XML parser reader — **no Apache POI** |
| CSV | In-app RFC-4180-style parser/writer |
| PDF | `android.graphics.pdf.PdfDocument` (platform) |
| Files | Storage Access Framework + FileProvider sharing — **zero permissions** |
| Tests | JUnit unit tests for pricing/SQM formulas and optimizer invariants |

No paid services are used anywhere; there is nothing to subscribe to in order to run or publish the app.

## Build & run

1. Open this folder in **Android Studio** (Ladybug or newer) — it installs SDK 35 automatically, or:
2. From a terminal with JDK 17 + Android SDK 35 installed:
   ```bash
   ./gradlew testDebugUnitTest   # unit tests (formulas + optimizer)
   ./gradlew assembleDebug       # debug APK
   ./gradlew bundleRelease       # release App Bundle for Play (sign first — see docs/PLAY_STORE.md)
   ```
3. Run on a device/emulator (API 26+).

Unit tests cover: 0.5 SQM floor, SGU/DGU rate formulas (incl. the reference worked example 119.39), ≥4 SQM surcharge, wastage %, house margin buckets, packer conservation/no-overlap/rotation.

## Project layout

```
app/src/main/java/proglass/
  MainActivity.kt        entry, navigation back-stack, splash + terms gate
  model/Models.kt        Inquiry, Proforma (Step 4 sections, Step 5 lines, Step 6 charges), stocks
  core/Calc.kt           SQM/money rules, manual row pricing, Step 5/6 math (ported)
  core/Store.kt          on-device JSON store, numbering, inquiry→proforma conversion
  core/Files.kt          Excel/CSV/PDF engine + import/export row builders
  optimize/Optimizer.kt  guillotine engine port (margins, packer, governor, remnants, cuts)
  ui/                    Theme, Splash, Home, Inquiry, Proforma wizard, Optimization, About/Legal
docs/                    PLAY_STORE.md · PRIVACY_POLICY.md · TERMS.md · FORMULAS_AND_FORMATS.md · OPTIMIZATION_ENGINE.md
assets/icon-512.png      Play Store 512×512 icon
```

## Publishing

Follow **[docs/PLAY_STORE.md](docs/PLAY_STORE.md)** — signing, the privacy-policy URL (host `docs/PRIVACY_POLICY.md` via GitHub Pages or your site), Data Safety answers (“No data collected”), content-rating guidance and the pre-submission smoke test are all spelled out. The app requests **no permissions and has no INTERNET permission**, which keeps the review surface minimal.

## Reference

Business logic for the proforma flow was ported from the desktop reference
([ProGlassAutomationADV](https://github.com/ZuberSaleem/ProGlassAutomationADV/tree/arena/f61d80ff-proglassautomationadv)),
**Steps 4, 5 and 6 only** — the Step 4 spec generator, the Step 5 grid
(SQM/LM/value rules incl. the ≥4 SQM surcharge), and Step 6 charge templates &
metrics — plus the inquiry lifecycle/validation rules and the guillotine
optimization engine (margin profiles, PlatePattern scoring, cut steps, remnant reuse).

> ⚠️ Estimates disclaimer: rates, quantities and cut plans are calculated from your inputs. Always verify against supplier sheets and local tax rules before quoting, billing or cutting production glass.
