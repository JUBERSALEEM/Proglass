package proglass

import proglass.core.LineCalc
import proglass.core.ManualPricing
import proglass.core.SqmCalc
import proglass.model.ChargeState
import proglass.model.GlassLine
import proglass.model.GlassTypes
import proglass.model.SpecSection
import org.junit.Assert.assertEquals
import org.junit.Test

class CalcTest {

    @Test
    fun panelSqmAppliesHalfSqmFloor() {
        // 1000 x 400 mm = 0.400 SQM -> billed as the 0.500 minimum (reference rule).
        assertEquals(0.5, SqmCalc.panel(1000, 400), 1e-9)
        assertEquals(1.8, SqmCalc.panel(1200, 1500), 1e-9)
        assertEquals(0.0, SqmCalc.panel(0, 1500), 1e-9)
        assertEquals(18.0, SqmCalc.total(1200, 1500, 10), 1e-9)
    }

    @Test
    fun lineMetricsLmAndTotals() {
        val line = GlassLine(w1 = 1200, h1 = 1500, qty = 10)
        val m = LineCalc.metrics(line, perimeterFactor = 2)
        assertEquals(1.8, m.sqm1, 1e-9)
        assertEquals(18.0, m.totalSqm, 1e-9)
        assertEquals(54.0, m.lm1, 1e-9) // (1200+1500)/1000 * 2 * 10
    }

    @Test
    fun manualPricingIsTotalSqmTimesPrice() {
        // No calculated rates any more: Price is typed per row and
        // Total Price = Total SQM x Price (money rounding).
        val line = GlassLine(w1 = 1200, h1 = 1500, qty = 10, price = 100.0) // 18.0 SQM
        assertEquals(1800.0, ManualPricing.lineValue(line), 1e-9)
        assertEquals(0.0, ManualPricing.lineValue(line.copy(price = 0.0)), 1e-9)
    }

    @Test
    fun specLabelGeneratedFromBuilds() {
        // Pane thickness, colour and finish are separate dropdown fields;
        // the label composes them (e.g. "6mm Clear FT").
        val sgu = SpecSection(glassType = GlassTypes.SGU)
        assertEquals("6mm Clear FT", sgu.generatedSpecLabel)
        val dgu = SpecSection(glassType = GlassTypes.DGU, pane2Color = "Bronze")
        assertEquals("6mm Clear FT + 12mm Normal + 6mm Bronze FT", dgu.generatedSpecLabel)
        val warmEdge = dgu.copy(spacerSizeMm = 16, spacerType = "Warm Edge")
        assertEquals("6mm Clear FT + 16mm Warm Edge + 6mm Bronze FT", warmEdge.generatedSpecLabel)
        val lam = SpecSection(glassType = GlassTypes.LAM, pane1Finish = "", pane2Finish = "")
        assertEquals("6mm Clear + PVB + 6mm Clear", lam.generatedSpecLabel)
        // Manual label override wins over the generated one.
        assertEquals("Custom label", dgu.copy(specLabel = "Custom label").displaySpecLabel)
    }

    @Test
    fun wastageChargeIsPercentOfGlassValue() {
        val metrics = proglass.core.PiMetrics(
            totalSqm1 = 10.0, totalSqm2 = 0.0, totalSqmBoth = 10.0,
            totalLm1 = 20.0, totalLm2 = 0.0, totalLmBoth = 20.0,
            totalPieces = 5, glassValue = 1000.0,
        )
        val wastage = ChargeState(key = "WASTAGE", enabled = true, rate = 7.5, sourceKey = "PERCENT")
        assertEquals(75.0, proglass.core.PiCalc.chargeAmount(wastage, metrics), 1e-9)
    }
}
