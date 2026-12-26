package proglass.core

import proglass.model.ChargeState
import proglass.model.ChargeTemplates
import proglass.model.ChargeUnit
import proglass.model.GlassLine
import proglass.model.LocalPurchaseOrder
import proglass.model.SpecSection
import proglass.model.ProformaInvoice
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

/**
 * Rounding policy, ported from the reference:
 *  - Money: 2 decimals, half away from zero (MoneyRounding.Round).
 *  - SQM / LM quantities: 3 decimals (SqmCalculator / GlassItemRow maths).
 */
object Money {
    /**
     * Rounds to 2dp HALF_UP. Non-finite input (NaN/Infinity — only reachable
     * from legacy/hostile data now that entry fields guard against it,
     * Phase 2 DA-17) coerces to 0 instead of throwing, so rendering a
     * document can never crash on a bad stored value.
     */
    fun round(v: Double): Double =
        if (v.isFinite()) BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toDouble() else 0.0

    fun fmt(v: Double, currency: String = ""): String {
        val s = String.format(Locale.US, "%,.2f", round(v))
        return if (currency.isBlank()) s else "$s $currency"
    }

    fun fmtRate(v: Double): String = String.format(Locale.US, "%,.2f", round(v))
}

/**
 * SQM calculator — single source of truth, ported from the reference
 * `SqmCalculator` + `GlassItemRow.RecalculateAll`:
 *
 *   panel SQM  = max(0.5, round3(W x H / 1_000_000))   (0.5 m² billable floor)
 *   total SQM  = round3(panel SQM x Qty)
 *   LM         = round3((W + H) / 1000 x perimeterFactor x Qty)
 */
object SqmCalc {
    const val MIN_SQM_PER_PANEL = 0.5

    fun panel(widthMm: Int, heightMm: Int): Double {
        if (widthMm <= 0 || heightMm <= 0) return 0.0
        val actual = BigDecimal(widthMm).multiply(BigDecimal(heightMm))
            .divide(BigDecimal(1_000_000), MathContext(20))
            .setScale(3, RoundingMode.HALF_EVEN)
            .toDouble()
        return if (actual < MIN_SQM_PER_PANEL) MIN_SQM_PER_PANEL else actual
    }

    fun total(widthMm: Int, heightMm: Int, qty: Int): Double {
        if (qty <= 0) return 0.0
        return round3(panel(widthMm, heightMm) * qty)
    }

    /** Physical sheet area — NO billable floor (inventory/costing). */
    fun sheetArea(widthMm: Int, heightMm: Int): Double {
        if (widthMm <= 0 || heightMm <= 0) return 0.0
        return BigDecimal(widthMm).multiply(BigDecimal(heightMm))
            .divide(BigDecimal(1_000_000), MathContext(20))
            .setScale(4, RoundingMode.HALF_EVEN)
            .toDouble()
    }

    /** True physical panel area — NO floor, unrounded (cut-area aggregates). */
    fun physicalPanel(widthMm: Int, heightMm: Int): Double =
        if (widthMm <= 0 || heightMm <= 0) 0.0 else widthMm.toDouble() * heightMm / 1_000_000.0

    fun linearMeters(w: Int, h: Int, perimeterFactor: Int, qty: Int): Double {
        if (w <= 0 || h <= 0 || qty <= 0) return 0.0
        // Long sum: w+h as Int overflows for unvalidated huge values.
        val meters = (w.toLong() + h.toLong()).toDouble() / 1000.0
        return round3(meters * perimeterFactor.coerceAtLeast(0) * qty)
    }

    /** Rounds to 3dp HALF_EVEN; non-finite input coerces to 0 (DA-17 defence in depth). */
    fun round3(v: Double): Double =
        if (v.isFinite()) BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_EVEN).toDouble() else 0.0

    fun fmt3(v: Double): String =
        if (v.isFinite()) String.format(Locale.US, "%.3f", v) else "0.000"
}

data class LineMetrics(
    val sqm1: Double,       // billed SQM of one pane-1 panel (0.5 floor applied)
    val totalSqm: Double,   // sqm1 x qty
    val sqm2: Double,       // billed SQM of one pane-2 panel
    val totalSqm2: Double,  // sqm2 x qty
    val lm1: Double,        // linear metres pane 1
    val lm2: Double,        // linear metres pane 2
) {
    companion object { val ZERO = LineMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0) }
}

object LineCalc {
    fun metrics(line: GlassLine, perimeterFactor: Int = 2): LineMetrics {
        val s1 = SqmCalc.panel(line.w1, line.h1)
        val s2 = SqmCalc.panel(line.w2, line.h2)
        val q = if (line.qty <= 0) 0 else line.qty
        return LineMetrics(
            sqm1 = s1,
            totalSqm = SqmCalc.round3(s1 * q),
            sqm2 = s2,
            totalSqm2 = SqmCalc.round3(s2 * q),
            lm1 = SqmCalc.linearMeters(line.w1, line.h1, perimeterFactor, q),
            lm2 = SqmCalc.linearMeters(line.w2, line.h2, perimeterFactor, q),
        )
    }

    fun isDoubleGlass(line: GlassLine): Boolean = line.w2 > 0 && line.h2 > 0
}

/**
 * Manual row pricing (Step 5). There is deliberately NO per-SQM rate
 * calculation anywhere in the app: the Price column is typed by the user
 * per row and Total Price = Total SQM x Price (money rounding 2dp).
 */
object ManualPricing {
    /** Total Price for one row from its manually entered Price/SQM. */
    fun lineValue(line: GlassLine): Double {
        // Legacy/hostile prices (negative/NaN/Infinity in stored data) count
        // as 0 here; entry validation rejects them with a message (DA-04/17).
        val price = InputSafety.nonNegativeFiniteOrZero(line.price)
        return Money.round(SqmCalc.total(line.w1, line.h1, line.qty) * price)
    }

    /** Alias matching the document wording. */
    fun totalPrice(line: GlassLine): Double = lineValue(line)
}

/** Aggregated Step 5 metrics — everything Step 6 charges are driven from. */
data class PiMetrics(
    val totalSqm1: Double,
    val totalSqm2: Double,
    val totalSqmBoth: Double,
    val totalLm1: Double,
    val totalLm2: Double,
    val totalLmBoth: Double,
    val totalPieces: Int,
    val glassValue: Double,
)

object PiCalc {
    fun sectionOf(pi: ProformaInvoice, groupIndex: Int): SpecSection =
        pi.sections.getOrNull(groupIndex) ?: pi.sections.firstOrNull() ?: SpecSection()

    fun metrics(pi: ProformaInvoice): PiMetrics {
        var s1 = 0.0; var s2 = 0.0; var l1 = 0.0; var l2 = 0.0; var pieces = 0; var value = 0.0
        for (line in pi.lines) {
            val sec = sectionOf(pi, line.groupIndex)
            val m = LineCalc.metrics(line, sec.perimeterFactor)
            s1 += m.totalSqm; s2 += m.totalSqm2; l1 += m.lm1; l2 += m.lm2
            if (line.isValid) pieces += line.qty
            value += ManualPricing.lineValue(line)
        }
        return PiMetrics(
            totalSqm1 = SqmCalc.round3(s1), totalSqm2 = SqmCalc.round3(s2),
            totalSqmBoth = SqmCalc.round3(s1 + s2),
            totalLm1 = SqmCalc.round3(l1), totalLm2 = SqmCalc.round3(l2),
            totalLmBoth = SqmCalc.round3(l1 + l2),
            totalPieces = pieces, glassValue = Money.round(value),
        )
    }

    /** Quantity a Step 6 charge is charged on (metric source -> quantity). */
    fun chargeQty(charge: ChargeState, metrics: PiMetrics): Double {
        charge.qtyOverride?.let { return it }
        val t = ChargeTemplates.byKey(charge.key)
        if (t.key == "DELIVERY") return 1.0 // reference behaviour: always 1 trip
        return when (charge.sourceKey.uppercase()) {
            "SQM1" -> metrics.totalSqm1
            "SQM2" -> metrics.totalSqm2
            "SQM_BOTH", "SQM_COMBINED" -> metrics.totalSqmBoth
            "LM1" -> metrics.totalLm1
            "LM2" -> metrics.totalLm2
            "LM_BOTH", "LM_COMBINED" -> metrics.totalLmBoth
            "PIECES", "TOTAL_PIECES", "QTY" -> metrics.totalPieces.toDouble()
            "PERCENT" -> metrics.glassValue
            "FLAT" -> 1.0
            else -> when (t.unit) {
                ChargeUnit.SQM -> metrics.totalSqm1
                ChargeUnit.LM -> metrics.totalLm1
                ChargeUnit.QTY -> metrics.totalPieces.toDouble()
                ChargeUnit.FLAT -> 1.0
                ChargeUnit.PERCENT_GLASS -> metrics.glassValue
            }
        }
    }

    fun chargeAmount(charge: ChargeState, metrics: PiMetrics): Double {
        if (!charge.enabled) return 0.0
        val t = ChargeTemplates.byKey(charge.key)
        // Legacy/hostile rates & quantity overrides (negative/non-finite in
        // stored data) count as 0; entry validation rejects them (DA-04).
        val rate = InputSafety.nonNegativeFiniteOrZero(charge.rate)
        val qty = InputSafety.nonNegativeFiniteOrZero(chargeQty(charge, metrics))
        return if (t.unit == ChargeUnit.PERCENT_GLASS)
            Money.round(metrics.glassValue * rate / 100.0)
        else Money.round(qty * rate)
    }

    fun otherChargesTotal(pi: ProformaInvoice, metrics: PiMetrics = metrics(pi)): Double {
        var sum = pi.charges.sumOf { chargeAmount(it, metrics) }
        sum += pi.customCharges.sumOf { Money.round(InputSafety.nonNegativeFiniteOrZero(it.amount)) }
        return Money.round(sum)
    }

    data class Totals(
        val glassValue: Double,
        val otherCharges: Double,
        val subtotal: Double,
        val discountAmount: Double,
        val taxable: Double,
        val taxAmount: Double,
        val grandTotal: Double,
        val metrics: PiMetrics,
    )

    fun totals(pi: ProformaInvoice): Totals {
        val m = metrics(pi)
        val other = otherChargesTotal(pi, m)
        val subtotal = Money.round(m.glassValue + other)
        // Effective percentages are coerced to 0..100 for calculation so a
        // legacy/hostile stored value (e.g. discount 150%) can never produce
        // a negative taxable/grand total on a customer document (DA-04).
        // Entry validation rejects out-of-range input with a clear error;
        // the stored record itself is NOT rewritten by this guard.
        val discountPct = InputSafety.percentForCalc(pi.discountPercent)
        val taxPct = InputSafety.percentForCalc(pi.taxPercent)
        val discount = Money.round(subtotal * discountPct / 100.0)
        val taxable = Money.round(subtotal - discount)
        val tax = Money.round(taxable * taxPct / 100.0)
        return Totals(m.glassValue, other, subtotal, discount, taxable, tax, Money.round(taxable + tax), m)
    }

    /** Inquiry totals (no prices): billed SQM per pane and piece count. */
    fun inquirySqm(lines: List<GlassLine>, perimeterFactor: Int = 2): Triple<Double, Double, Int> {
        var s1 = 0.0; var s2 = 0.0; var pieces = 0
        for (line in lines) {
            val m = LineCalc.metrics(line, perimeterFactor)
            s1 += m.totalSqm; s2 += m.totalSqm2
            if (line.isValid) pieces += line.qty
        }
        return Triple(SqmCalc.round3(s1), SqmCalc.round3(s2), pieces)
    }
}

/**
 * LPO totals reuse the proforma engine: an LPO is a priced snapshot of a
 * PI (Step 5 lines + Step 6 charges), so it converts to a throwaway
 * [ProformaInvoice] and [PiCalc] does all the money maths.
 */
object LpoCalc {
    fun asPi(lpo: LocalPurchaseOrder): ProformaInvoice = ProformaInvoice(
        id = lpo.id,
        number = lpo.number,
        customerName = lpo.supplierName,
        customerLocation = lpo.supplierLocation,
        projectName = lpo.projectName,
        projectDescription = lpo.projectDescription,
        salesmanName = lpo.preparedBy,
        date = lpo.date,
        status = lpo.status,
        currency = lpo.currency,
        notes = lpo.notes,
        terms = lpo.terms,
        discountPercent = lpo.discountPercent,
        taxPercent = lpo.taxPercent,
        sections = lpo.sections.ifEmpty { listOf(SpecSection()) },
        lines = lpo.lines,
        charges = lpo.charges,
        customCharges = lpo.customCharges,
        inquiryNumber = lpo.inquiryNumber,
    )

    fun totals(lpo: LocalPurchaseOrder): PiCalc.Totals = PiCalc.totals(asPi(lpo))
    fun metrics(lpo: LocalPurchaseOrder): PiMetrics = PiCalc.metrics(asPi(lpo))
}
