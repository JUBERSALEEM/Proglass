package proglass

import proglass.core.DocNumbers
import proglass.core.InputSafety
import proglass.core.LineCalc
import proglass.core.ManualPricing
import proglass.core.Money
import proglass.core.PiCalc
import proglass.core.PiMetrics
import proglass.core.SqmCalc
import proglass.model.ChargeState
import proglass.model.CustomCharge
import proglass.model.GlassLine
import proglass.model.LocalPurchaseOrder
import proglass.model.ProformaInvoice
import proglass.model.StockSheet
import proglass.model.ValidationLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2 regression tests — calculation and input safety
 * (DA-03 qty integrity, DA-04 percent bounds, DA-14 numbering,
 * DA-15 stocks semantics, DA-17 decimal/non-finite guards,
 * DA-28 isEmpty contract, DA-31 schema/version essentials).
 * Executed by the unit-tests.yml CI workflow; see
 * docs/PROGLASS_PHASE2_COMPLETION_REPORT.md for recorded results.
 */
class InputSafetyTest {

    // ── DA-03: zero quantity is legitimate and must be preserved ────────────

    @Test
    fun qtyOnLoadPreservesZero() {
        assertEquals(0, InputSafety.qtyOnLoad(0))
        assertEquals(7, InputSafety.qtyOnLoad(7))
        assertEquals(0, InputSafety.qtyOnLoad(-3))
        assertEquals(1, InputSafety.qtyOnLoad(1))
    }

    @Test
    fun qtyZeroLineContributesNothingAnywhere() {
        val line = GlassLine(w1 = 1200, h1 = 1500, qty = 0, price = 100.0)
        val m = LineCalc.metrics(line, perimeterFactor = 2)
        assertEquals(0.0, m.totalSqm, 1e-9)
        assertEquals(0.0, m.totalSqm2, 1e-9)
        assertEquals(0.0, m.lm1, 1e-9)
        assertEquals(0.0, ManualPricing.lineValue(line), 1e-9)
        assertEquals(0.0, SqmCalc.total(1200, 1500, 0), 1e-9)
    }

    @Test
    fun qtyZeroLineExcludedFromPiecesAndGlassValue() {
        val pi = ProformaInvoice(
            charges = emptyList(),
            lines = listOf(
                GlassLine(w1 = 1200, h1 = 1500, qty = 2, price = 100.0), // 3.6 SQM -> 360
                GlassLine(w1 = 1200, h1 = 1500, qty = 0, price = 100.0), // cleared qty -> nothing
            ),
        )
        val m = PiCalc.metrics(pi)
        assertEquals(2, m.totalPieces)
        assertEquals(360.0, m.glassValue, 1e-9)
    }

    // ── DA-04: discount/tax boundaries ──────────────────────────────────────

    private fun piWithSubtotal1000(discount: Double, tax: Double) = ProformaInvoice(
        customerName = "Customer", projectName = "Project",
        charges = emptyList(),
        customCharges = listOf(CustomCharge(amount = 1000.0)),
        discountPercent = discount, taxPercent = tax,
    )

    @Test
    fun discount100ZeroesTaxableTaxAndGrand() {
        val t = PiCalc.totals(piWithSubtotal1000(discount = 100.0, tax = 5.0))
        assertEquals(1000.0, t.subtotal, 1e-9)
        assertEquals(1000.0, t.discountAmount, 1e-9)
        assertEquals(0.0, t.taxable, 1e-9)
        assertEquals(0.0, t.taxAmount, 1e-9)
        assertEquals(0.0, t.grandTotal, 1e-9)
    }

    @Test
    fun discount150LegacyNeverProducesNegativeTotals() {
        // Stored out-of-range value (pre-validation record): calculation must
        // stay safe (effective 100%) without rewriting the record.
        val t = PiCalc.totals(piWithSubtotal1000(discount = 150.0, tax = 5.0))
        assertEquals(0.0, t.taxable, 1e-9)
        assertEquals(0.0, t.grandTotal, 1e-9)
        assertTrue(t.grandTotal >= 0.0)
    }

    @Test
    fun taxBoundariesZero100AndLegacy250() {
        val none = PiCalc.totals(piWithSubtotal1000(discount = 0.0, tax = 0.0))
        assertEquals(0.0, none.taxAmount, 1e-9)
        assertEquals(1000.0, none.grandTotal, 1e-9)

        val full = PiCalc.totals(piWithSubtotal1000(discount = 0.0, tax = 100.0))
        assertEquals(1000.0, full.taxAmount, 1e-9)
        assertEquals(2000.0, full.grandTotal, 1e-9)

        val legacy = PiCalc.totals(piWithSubtotal1000(discount = 0.0, tax = 250.0))
        assertEquals(1000.0, legacy.taxAmount, 1e-9) // effective 100%, never 250%
        assertEquals(2000.0, legacy.grandTotal, 1e-9)
    }

    @Test
    fun negativeAndNonFinitePercentsSanitizedForCalculation() {
        val neg = PiCalc.totals(piWithSubtotal1000(discount = -50.0, tax = -5.0))
        assertEquals(0.0, neg.discountAmount, 1e-9)
        assertEquals(0.0, neg.taxAmount, 1e-9)
        assertEquals(1000.0, neg.grandTotal, 1e-9)

        val nan = PiCalc.totals(piWithSubtotal1000(discount = Double.NaN, tax = Double.POSITIVE_INFINITY))
        assertEquals(1000.0, nan.grandTotal, 1e-9)
    }

    @Test
    fun validateProformaRejectsOutOfRangePercents() {
        fun errors(discount: Double, tax: Double) =
            ValidationLimits.validateProforma(
                piWithSubtotal1000(discount, tax).copy(charges = emptyList(), customCharges = emptyList()),
            )
        assertTrue(errors(0.0, 5.0).isEmpty())
        assertTrue(errors(100.0, 100.0).isEmpty())
        assertTrue(errors(150.0, 5.0).any { it.contains("Discount must be between") })
        assertTrue(errors(100.01, 5.0).any { it.contains("Discount must be between") })
        assertTrue(errors(-1.0, 5.0).any { it.contains("Discount must be between") })
        assertTrue(errors(0.0, 101.0).any { it.contains("Tax must be between") })
        assertTrue(errors(Double.NaN, 5.0).any { it.contains("Discount must be between") })
        assertTrue(errors(0.0, Double.POSITIVE_INFINITY).any { it.contains("Tax must be between") })
    }

    @Test
    fun validateLpoRejectsBadPercentsAndMissingSupplier() {
        val blank = ValidationLimits.validateLpo(LocalPurchaseOrder(charges = emptyList()))
        assertTrue(blank.any { it.contains("Supplier name is required") })

        val bad = ValidationLimits.validateLpo(
            LocalPurchaseOrder(supplierName = "Supplier", discountPercent = 150.0, charges = emptyList()),
        )
        assertTrue(bad.any { it.contains("Discount must be between") })
    }

    @Test
    fun validateProformaRejectsNegativeChargeValues() {
        val pi = piWithSubtotal1000(0.0, 5.0).copy(
            charges = listOf(ChargeState(key = "POLISH", enabled = true, rate = -1.0, sourceKey = "LM1")),
        )
        assertTrue(ValidationLimits.validateProforma(pi).any { it.contains("Charge rates") })

        val pi2 = piWithSubtotal1000(0.0, 5.0).copy(
            charges = emptyList(),
            customCharges = listOf(CustomCharge(amount = -50.0)),
        )
        assertTrue(ValidationLimits.validateProforma(pi2).any { it.contains("Additional charges") })
    }

    @Test
    fun recalculationAfterEditingDiscount() {
        val before = PiCalc.totals(piWithSubtotal1000(discount = 10.0, tax = 5.0))
        assertEquals(900.0, before.taxable, 1e-9)
        assertEquals(45.0, before.taxAmount, 1e-9)
        assertEquals(945.0, before.grandTotal, 1e-9)

        val after = PiCalc.totals(piWithSubtotal1000(discount = 20.0, tax = 5.0))
        assertEquals(800.0, after.taxable, 1e-9)
        assertEquals(840.0, after.grandTotal, 1e-9)
    }

    // ── DA-14: document numbering ───────────────────────────────────────────

    @Test
    fun nextSeqNeverReusesDeletedHighestNumber() {
        // PI-2026-002 was allocated (high-water = 2) then deleted; the next
        // allocation must be 3, not a reused 2.
        val highWater = mutableMapOf("PI-2026" to 2)
        val seq = DocNumbers.nextSeq("PI", "2026", listOf("PI-2026-001"), highWater)
        assertEquals(3, seq)
        assertEquals("PI-2026-003", DocNumbers.format("PI", "2026", seq))
    }

    @Test
    fun nextSeqHonoursManuallyTypedNumbers() {
        val seq = DocNumbers.nextSeq("PI", "2026", listOf("PI-2026-050", "PI-2025-999"), emptyMap())
        assertEquals(51, seq)
    }

    @Test
    fun docNumberParsing() {
        assertEquals(7, DocNumbers.seqOf("PI", "2026", "PI-2026-007"))
        assertNull(DocNumbers.seqOf("PI", "2026", "PI-2025-007"))
        assertNull(DocNumbers.seqOf("PI", "2026", "INQ-2026-007"))
        assertEquals(Triple("INQ", "2026", 12), DocNumbers.parse("INQ-2026-012"))
        assertNull(DocNumbers.parse("PI-2026-"))
        assertNull(DocNumbers.parse("XX-2026-001"))
        assertNull(DocNumbers.parse("PI2026001"))
    }

    @Test
    fun bumpFromNumbersDerivesLegacyHighWater() {
        val hw = DocNumbers.bumpFromNumbers(
            mutableMapOf(),
            listOf("INQ-2026-003", "INQ-2026-001", "INQ-2025-009", "junk", ""),
        )
        assertEquals(3, hw["INQ-2026"])
        assertEquals(9, hw["INQ-2025"])
        assertEquals(2, hw.size)
    }

    @Test
    fun duplicateNumberDetection() {
        val docs = listOf("a" to "PI-2026-004", "b" to "PI-2026-005")
        assertTrue(DocNumbers.findDuplicate("PI-2026-004", "b", docs))
        assertTrue(DocNumbers.findDuplicate(" pi-2026-004 ", "b", docs))
        assertFalse(DocNumbers.findDuplicate("PI-2026-004", "a", docs))
        assertFalse(DocNumbers.findDuplicate("PI-2026-006", "b", docs))
        assertFalse(DocNumbers.findDuplicate("", "b", docs))
    }

    @Test
    fun validateProformaDuplicateNumberIsBlockingError() {
        val pi = piWithSubtotal1000(0.0, 5.0).copy(id = "b", number = "PI-2026-004", charges = emptyList())
        val others = listOf("a" to "PI-2026-004")
        assertTrue(
            ValidationLimits.validateProforma(pi, others).any { it.contains("already used") },
        )
        // Same document keeping its own number is fine.
        val own = pi.copy(id = "a")
        assertTrue(
            ValidationLimits.validateProforma(own, others).none { it.contains("already used") },
        )
    }

    // ── DA-15: stocks-empty semantics ───────────────────────────────────────

    @Test
    fun explicitEmptyStocksAreRespected() {
        val result = InputSafety.stocksOnLoad(
            hasStocksKey = true,
            parsed = emptyList(),
            defaults = { listOf(StockSheet(label = "marker-default")) },
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun absentStocksKeySeedsDefaults() {
        val defaults = listOf(StockSheet(label = "marker-default"))
        val result = InputSafety.stocksOnLoad(
            hasStocksKey = false,
            parsed = emptyList(),
            defaults = { defaults },
        )
        assertEquals(defaults, result)
    }

    // ── DA-17: decimal caps + non-finite guards ─────────────────────────────

    @Test
    fun moneyRoundCoercesNonFiniteToZero() {
        assertEquals(0.0, Money.round(Double.POSITIVE_INFINITY), 1e-9)
        assertEquals(0.0, Money.round(Double.NaN), 1e-9)
        assertEquals(0.0, Money.round(Double.NEGATIVE_INFINITY), 1e-9)
        assertEquals("0.00", Money.fmt(Double.POSITIVE_INFINITY))
        assertEquals(12.5, Money.round(12.5), 1e-9)
    }

    @Test
    fun round3CoercesNonFiniteToZero() {
        assertEquals(0.0, SqmCalc.round3(Double.POSITIVE_INFINITY), 1e-9)
        assertEquals(0.0, SqmCalc.round3(Double.NaN), 1e-9)
        assertEquals("0.000", SqmCalc.fmt3(Double.NaN))
    }

    @Test
    fun parseFiniteDoubleRejectsMalformedAndHugeInput() {
        assertEquals(12.5, InputSafety.parseFiniteDouble("12.5")!!, 1e-9)
        assertEquals(12.0, InputSafety.parseFiniteDouble("12.")!!, 1e-9)
        assertNull(InputSafety.parseFiniteDouble(""))
        assertNull(InputSafety.parseFiniteDouble("1.2.3"))
        assertNull(InputSafety.parseFiniteDouble("9".repeat(400))) // 400 digits -> Infinity
        assertEquals(999999999999.0, InputSafety.parseFiniteDouble("999999999999")!!, 1e-9)
    }

    @Test
    fun decimalTextAcceptanceCapsLengthAndDots() {
        assertFalse(InputSafety.isAcceptableDecimalText("9".repeat(400)))
        assertFalse(InputSafety.isAcceptableDecimalText("1.2.3"))
        assertFalse(InputSafety.isAcceptableDecimalText("1234567890123")) // 13 chars
        assertTrue(InputSafety.isAcceptableDecimalText("123456789012")) // 12 chars
        assertTrue(InputSafety.isAcceptableDecimalText("12.5"))
        assertTrue(InputSafety.isAcceptableDecimalText(""))
        assertTrue(InputSafety.isAcceptableDecimalText("."))
        assertTrue(InputSafety.isAcceptableDecimalText("12."))
    }

    @Test
    fun validateLinesRejectsNegativeAndNonFinitePrices() {
        fun errs(price: Double) = ValidationLimits.validateLines(
            listOf(GlassLine(w1 = 100, h1 = 100, qty = 1, price = price)),
        )
        assertTrue(errs(10.0).isEmpty())
        assertTrue(errs(0.0).isEmpty())
        assertTrue(errs(-1.0).any { it.contains("price must be") })
        assertTrue(errs(Double.NaN).any { it.contains("price must be") })
        assertTrue(errs(Double.POSITIVE_INFINITY).any { it.contains("price must be") })
    }

    // ── DA-28: isEmpty contract ─────────────────────────────────────────────

    @Test
    fun qtyOnlyAndPriceOnlyRowsAreNotEmpty() {
        assertFalse(GlassLine(qty = 5).isEmpty)
        assertFalse(GlassLine(price = 10.0).isEmpty)
        assertTrue(GlassLine(qty = 0).isEmpty)
    }

    @Test
    fun qtyOnlyRowIsValidatedAgainstCeiling() {
        // Previously skipped as "empty": 200,000 qty escaped the ceiling check.
        val errors = ValidationLimits.validateLines(listOf(GlassLine(qty = 200_000)))
        assertTrue(errors.any { it.contains("quantity exceeds") })
    }

    @Test
    fun fullyBlankRowIsStillSkipped() {
        assertTrue(ValidationLimits.validateLines(listOf(GlassLine(qty = 0))).isEmpty())
    }

    // ── DA-31: schema version essentials ────────────────────────────────────

    @Test
    fun schemaVersionGate() {
        InputSafety.requireSupportedSchemaVersion(hasVersion = false, version = null)
        InputSafety.requireSupportedSchemaVersion(hasVersion = true, version = 1)
        InputSafety.requireSupportedSchemaVersion(hasVersion = true, version = 1.0)
        assertVersionRejected(hasVersion = true, version = 2)
        assertVersionRejected(hasVersion = true, version = 0)
        assertVersionRejected(hasVersion = true, version = "1")
        assertVersionRejected(hasVersion = true, version = null)
        assertVersionRejected(hasVersion = true, version = 1.5)
    }

    private fun assertVersionRejected(hasVersion: Boolean, version: Any?) {
        val thrown = runCatching {
            InputSafety.requireSupportedSchemaVersion(hasVersion, version)
        }.exceptionOrNull()
        assertTrue("version=$version must be rejected", thrown is IllegalArgumentException)
    }

    // ── Numeric integrity (§3C): overflow, rounding, large values ───────────

    @Test
    fun linearMetersDoesNotOverflowInt() {
        // (2 * Int.MAX_VALUE) summed as Int would wrap negative.
        val v = SqmCalc.linearMeters(Int.MAX_VALUE, Int.MAX_VALUE, 2, 1)
        assertTrue(v.isFinite())
        assertEquals(8589934.588, v, 1e-6)
        // Negative perimeter factor contributes nothing.
        assertEquals(0.0, SqmCalc.linearMeters(1000, 1000, -2, 1), 1e-9)
    }

    @Test
    fun stockSheetAreaDoesNotOverflowInt() {
        // 100000 * 100000 overflows Int; Double math gives the true 10,000 SQM.
        assertEquals(10000.0, StockSheet(widthMm = 100000, heightMm = 100000).areaSqm, 1e-9)
    }

    @Test
    fun moneyAndQuantityRoundingModes() {
        // Money 2dp HALF_UP (via BigDecimal.valueOf string form).
        assertEquals(2.01, Money.round(2.005), 1e-9)
        assertEquals(2.68, Money.round(2.675), 1e-9)
        assertEquals(1800.0, Money.round(1800.004), 1e-9)
        // Quantities 3dp HALF_EVEN.
        assertEquals(0.002, SqmCalc.round3(0.0015), 1e-9)
        assertEquals(0.002, SqmCalc.round3(0.0025), 1e-9)
    }

    @Test
    fun largeValuesAreExact() {
        assertEquals(400.0, SqmCalc.panel(20_000, 20_000), 1e-9)
        val line = GlassLine(w1 = 1200, h1 = 1500, qty = 10, price = 100_000.0) // 18 SQM
        assertEquals(1_800_000.0, ManualPricing.lineValue(line), 1e-9)
    }

    @Test
    fun negativeDimensionsAndQtyAreSafeInCalcAndRejectedByValidation() {
        assertEquals(0.0, SqmCalc.panel(-100, 100), 1e-9)
        assertEquals(0.0, SqmCalc.total(1000, 1000, -5), 1e-9)
        val errors = ValidationLimits.validateLines(
            listOf(GlassLine(w1 = 100, h1 = 100, qty = -1)),
        )
        assertTrue(errors.any { it.contains("cannot be negative") })
    }

    @Test
    fun chargeGuardsNeutraliseLegacyNegativeValues() {
        val metrics = PiMetrics(
            totalSqm1 = 10.0, totalSqm2 = 0.0, totalSqmBoth = 10.0,
            totalLm1 = 20.0, totalLm2 = 0.0, totalLmBoth = 20.0,
            totalPieces = 5, glassValue = 1000.0,
        )
        val negativeRate = ChargeState(key = "POLISH", enabled = true, rate = -5.0, sourceKey = "LM1")
        assertEquals(0.0, PiCalc.chargeAmount(negativeRate, metrics), 1e-9)

        val pi = ProformaInvoice(
            charges = emptyList(),
            customCharges = listOf(CustomCharge(amount = -50.0), CustomCharge(amount = 100.0)),
        )
        assertEquals(100.0, PiCalc.otherChargesTotal(pi, metrics), 1e-9)
    }
}
