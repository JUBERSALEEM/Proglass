package com.jubersaleem.proglass

import com.jubersaleem.proglass.core.LineCalc
import com.jubersaleem.proglass.core.PricingCalc
import com.jubersaleem.proglass.core.SqmCalc
import com.jubersaleem.proglass.model.ChargeState
import com.jubersaleem.proglass.model.GlassLine
import com.jubersaleem.proglass.model.GlassTypes
import com.jubersaleem.proglass.model.PricingSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun sguRateMatchesReferenceFormula() {
        // SGU: (46 / 0.85 + 15 + 25) * 1.15 = 108.24 (reference defaults).
        val sec = PricingSection(
            glassType = GlassTypes.SGU, price1 = 46.0, cuttingCost = 15.0,
            temperingCost = 25.0, yieldFactor = 0.85, marginPercent = 15.0,
        )
        assertEquals(94.12, PricingCalc.basis(sec), 1e-9)
        assertEquals(108.24, PricingCalc.estimatedRate(sec), 1e-9)
    }

    @Test
    fun dguRateMatchesReferenceWorkedExample() {
        // Reference worked example: (25 + 25)/0.85 + 45 spacer = 103.82 basis; x1.15 = 119.39.
        val sec = PricingSection(
            glassType = GlassTypes.DGU, price1 = 25.0, price2 = 25.0, spacerPrice = 45.0,
            yieldFactor = 0.85, marginPercent = 15.0,
        )
        assertEquals(103.82, PricingCalc.basis(sec), 0.001)
        assertEquals(119.39, PricingCalc.estimatedRate(sec), 0.001)
    }

    @Test
    fun surchargeAppliesAtFourSqmOrMore() {
        val sec = PricingSection(glassType = GlassTypes.SGU, price1 = 46.0, surchargePercent = 10.0)
        val small = GlassLine(w1 = 1200, h1 = 1500, qty = 1) // 1.8 SQM
        val big = GlassLine(w1 = 2000, h1 = 2000, qty = 1)   // 4.0 SQM
        assertEquals(PricingCalc.baseRate(sec), PricingCalc.effectiveRate(small, sec), 1e-9)
        assertEquals(PricingCalc.surchargeRate(sec), PricingCalc.effectiveRate(big, sec), 1e-9)
        // Manual row rate always wins.
        assertEquals(200.0, PricingCalc.effectiveRate(big.copy(rateOverride = 200.0), sec), 1e-9)
    }

    @Test
    fun yieldWarningAndFallback() {
        val sec = PricingSection(glassType = GlassTypes.SGU, price1 = 46.0, yieldFactor = 0.0)
        assertTrue(PricingCalc.yieldWarning(sec) != null)
        // yield 0 falls back to 1.0 instead of dividing by zero.
        assertEquals(46.0 + sec.cuttingCost + sec.temperingCost, PricingCalc.basis(sec), 0.01)
    }

    @Test
    fun wastageChargeIsPercentOfGlassValue() {
        val metrics = com.jubersaleem.proglass.core.PiMetrics(
            totalSqm1 = 10.0, totalSqm2 = 0.0, totalSqmBoth = 10.0,
            totalLm1 = 20.0, totalLm2 = 0.0, totalLmBoth = 20.0,
            totalPieces = 5, glassValue = 1000.0,
        )
        val wastage = ChargeState(key = "WASTAGE", enabled = true, rate = 7.5, sourceKey = "PERCENT")
        assertEquals(75.0, com.jubersaleem.proglass.core.PiCalc.chargeAmount(wastage, metrics), 1e-9)
    }
}
