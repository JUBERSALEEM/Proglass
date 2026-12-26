package com.jubersaleem.proglass.model

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

/** Inquiry lifecycle — same states as the desktop reference (InquiryStatuses). */
object InquiryStatuses {
    val ALL = listOf("Received", "Prepared", "Sent", "Confirmed", "Hold", "Cancelled")
    fun normalize(v: String?): String {
        val t = v?.trim().orEmpty()
        if (t.equals("On Hold", true)) return "Hold"
        if (t.equals("Canceled", true)) return "Cancelled"
        return ALL.firstOrNull { it.equals(t, true) } ?: "Received"
    }
}

/** Proforma invoice states — same states as the desktop reference (ProformaInvoiceStatus). */
object PiStatuses {
    val ALL = listOf("Draft", "Sent", "Approved", "Rejected", "Expired", "Cancelled")
    fun normalize(v: String?): String {
        val t = v?.trim().orEmpty()
        return ALL.firstOrNull { it.equals(t, true) } ?: t.ifBlank { "Draft" }
    }
}

/** Glass build types priced in Step 4 of the reference proforma wizard. */
object GlassTypes {
    val ALL = listOf("SGU", "DGU", "LAM", "DGU+LAM")
    const val SGU = "SGU"
    const val DGU = "DGU"
    const val LAM = "LAM"
    const val DGU_LAM = "DGU+LAM"
}

/**
 * One cut-size row. Shared by Inquiry and Proforma (Step 5 grid):
 * GlassRef, W1/H1 (pane 1, mm), W2/H2 (pane 2, mm, 0 for single glass),
 * Qty. SQM values are never stored — they are always derived (see
 * [com.jubersaleem.proglass.core.SqmCalc]), exactly like the desktop grid.
 */
data class GlassLine(
    val id: String = newId(),
    val glassRef: String = "",
    val w1: Int = 0,
    val h1: Int = 0,
    val w2: Int = 0,
    val h2: Int = 0,
    val qty: Int = 1,
    /** Spec-group index (proforma Step 5 groups / Step 4 sections). */
    val groupIndex: Int = 0,
    /** Proforma only: manually typed rate for this row (per SQM). Null = use group rate. */
    val rateOverride: Double? = null,
    val sort: Int = 0,
) {
    val isEmpty: Boolean
        get() = glassRef.isBlank() && w1 == 0 && h1 == 0 && w2 == 0 && h2 == 0
    val isValid: Boolean
        get() = w1 > 0 && h1 > 0 && qty > 0
}

/** Inquiry header + its scope-of-supply lines. Carries NO prices (by design). */
data class Inquiry(
    val id: String = newId(),
    val number: String = "",
    val reference: String = "Customer Inquiry",
    val customerName: String = "",
    val customerLocation: String = "",
    val projectName: String = "",
    val projectDescription: String = "",
    val salesmanName: String = "",
    val preparedBy: String = "",
    val status: String = "Received",
    val priority: String = "Normal",
    val notes: String = "",
    val receivedAt: String = "", // yyyy-MM-dd (local)
    val updatedAt: Long = System.currentTimeMillis(),
    val convertedPiNumber: String = "",
    val lines: List<GlassLine> = emptyList(),
)

/**
 * Step 4 "Pricing Estimator" section — one calculation section per spec
 * group. Unified field set; the UI shows the fields relevant to the
 * selected glass type and [com.jubersaleem.proglass.core.PricingCalc]
 * applies the exact reference formulas:
 *
 *   SGU     rate = (base / yield + cutting + tempering) x (1 + margin%)
 *   DGU     rate = ((outer + inner) / yield + spacer) x (1 + margin%)
 *   LAM     rate = ((outer + inner) / yield + pvb + cutting + tempering) x (1 + margin%)
 *   DGU+LAM rate = ((outer + lamOuter + lamInner) / yield + cutting
 *                   + tempering + interlayer + spacer) x (1 + margin%)
 */
data class PricingSection(
    val id: String = newId(),
    val name: String = "Spec 1",
    val specLabel: String = "",
    val glassType: String = GlassTypes.SGU,
    val thicknessLabel: String = "6mm Clear",
    // Pane prices per SQM (currency of the invoice).
    val price1: Double = 46.0,   // SGU base / DGU outer / LAM outer / DGU+LAM outer
    val price2: Double = 46.0,   // DGU inner / LAM inner
    val price3: Double = 25.0,   // DGU+LAM laminated panes (each)
    val cuttingCost: Double = 15.0,    // per SQM (LAM/DGU+LAM: total for all panes)
    val temperingCost: Double = 25.0,  // per SQM (LAM/DGU+LAM: total for all panes)
    val spacerPrice: Double = 45.0,    // DGU / DGU+LAM, per SQM
    val pvbRate: Double = 80.0,        // LAM interlayer (PVB), per SQM
    val interlayerPrice: Double = 30.0,// DGU+LAM interlayer, per SQM
    val yieldFactor: Double = 0.85,
    val marginPercent: Double = 15.0,
    // Step 5 group behaviour for this section.
    val surchargePercent: Double = 10.0, // panels >= 4 SQM use base x (1 + this%)
    val perimeterFactor: Int = 2,
    // Manual Step 5 base-rate override (reference: HasManualStep5BaseRateOverride).
    val manualBaseRate: Double? = null,
) {
    /** Base rate pushed to Step 5 rows: manual override wins over the Step 4 estimate. */
    val hasManualBaseRate: Boolean get() = manualBaseRate != null && manualBaseRate!! > 0
}

/** How a Step 6 charge quantity is driven. Mirrors the reference MetricOption keys. */
enum class ChargeUnit { SQM, LM, QTY, FLAT, PERCENT_GLASS }

data class ChargeTemplate(
    val key: String,
    val name: String,
    val description: String,
    val unit: ChargeUnit,
    val defaultRate: Double,
    val sourceKey: String,
)

/**
 * Step 6 predefined charge templates — ported 1:1 (names, units, default
 * rates and suggested metric sources) from the desktop reference
 * `PredefinedChargeTemplates.cs`. Rates are currency-per-unit defaults and
 * stay editable per invoice.
 */
object ChargeTemplates {
    val ALL: List<ChargeTemplate> = listOf(
        ChargeTemplate("ARGON_GAS", "Argon Gas (Sqm)", "Inert argon gas infusion inside the DGU cavity for thermal insulation.", ChargeUnit.SQM, 45.0, "SQM1"),
        ChargeTemplate("SILICON_BED", "Silicon bed (lm)", "Secondary sealant / structural silicone bed barrier for double glazing.", ChargeUnit.LM, 6.0, "LM1"),
        ChargeTemplate("SILICON_BED_SQM", "Silicon bed (Sqm)", "Silicone bed charged by area for special overlap jobs.", ChargeUnit.SQM, 6.0, "SQM1"),
        ChargeTemplate("OVERLAP", "Overlap (lm)", "Stepped laminate offset or spacer overlap edge charged by perimeter.", ChargeUnit.LM, 6.0, "LM1"),
        ChargeTemplate("OVERLAP_SQM", "Overlap (Sqm)", "Special overlap mode charged by glass area instead of perimeter.", ChargeUnit.SQM, 6.0, "SQM1"),
        ChargeTemplate("SHUTTER_BONDING", "Shutter Bonding (lm)", "Structural bonding of glazing glass sheets into the window shutter.", ChargeUnit.LM, 25.0, "LM_BOTH"),
        ChargeTemplate("MITRING", "Mitring (lm)", "Bevelled edge cutting (45 degrees) for custom joint assemblies.", ChargeUnit.LM, 30.0, "LM1"),
        ChargeTemplate("POLISH", "Polish (lm)", "Edge polishing charged by linear metre of pane perimeter.", ChargeUnit.LM, 6.0, "LM1"),
        ChargeTemplate("POLISH_MATCHED_LAM", "Polish — same-glass laminate (2x)", "Polish both panes (2x) when a laminate / DGU pair uses the same glass.", ChargeUnit.LM, 6.0, "LM_BOTH"),
        ChargeTemplate("CUTOUT", "Cutout (Qty)", "Water-jet internal precision cutouts for hinges and structural patches.", ChargeUnit.QTY, 50.0, "PIECES"),
        ChargeTemplate("HOLES", "Holes (Qty)", "Structural glass hole drilling (8-15mm) on CNC drillers.", ChargeUnit.QTY, 15.0, "PIECES"),
        ChargeTemplate("SANDBLASTING", "Sandblasting (Sqm)", "Surface abrasive frosting via silica sand blasting for decorative privacy.", ChargeUnit.SQM, 45.0, "SQM1"),
        ChargeTemplate("EDGE_GRINDING", "Edge Grinding (lm)", "Rough edge grinding before polish — smooths raw glass cut edges.", ChargeUnit.LM, 4.0, "LM1"),
        ChargeTemplate("COUNTERSUNK_HOLES", "Countersunk Holes (Qty)", "Countersunk hole drilling for flush-mounted screws.", ChargeUnit.QTY, 25.0, "PIECES"),
        ChargeTemplate("FAN_HOLES", "Fan Holes (Qty)", "Large-diameter fan / vent holes for exhaust and ventilation.", ChargeUnit.QTY, 35.0, "PIECES"),
        ChargeTemplate("DELIVERY", "Delivery (per trip)", "Site delivery charge — flat rate per trip (quantity always 1).", ChargeUnit.FLAT, 150.0, "FLAT"),
        ChargeTemplate("U_INSERT", "U-Insert (Sqm)", "U-channel gasket / rubber insertion for structural glazing edge sealing.", ChargeUnit.SQM, 10.0, "SQM1"),
        ChargeTemplate("WASTAGE", "Wastage (% of glass value)", "Wastage allowance charged as a percentage of the glass value.", ChargeUnit.PERCENT_GLASS, 0.0, "PERCENT"),
    )
    fun byKey(key: String): ChargeTemplate = ALL.firstOrNull { it.key == key } ?: ALL[0]
}

/** Per-invoice Step 6 charge row state (enabled toggle + rate + metric source). */
data class ChargeState(
    val key: String,
    val enabled: Boolean = false,
    val rate: Double = 0.0,
    val sourceKey: String = "",
    /** Manual quantity override; null = derive from the Step 5 metric source. */
    val qtyOverride: Double? = null,
) {
    companion object {
        fun defaults(): List<ChargeState> = ChargeTemplates.ALL.map {
            ChargeState(key = it.key, enabled = false, rate = it.defaultRate, sourceKey = it.sourceKey)
        }
    }
}

data class CustomCharge(
    val id: String = newId(),
    val name: String = "",
    val amount: Double = 0.0,
    val note: String = "",
)

/** Proforma invoice built from Step 4 (pricing), Step 5 (grid) and Step 6 (other charges). */
data class ProformaInvoice(
    val id: String = newId(),
    val number: String = "",
    val customerName: String = "",
    val customerLocation: String = "",
    val projectName: String = "",
    val projectDescription: String = "",
    val salesmanName: String = "",
    val date: String = "",          // yyyy-MM-dd
    val validityDays: Int = 30,
    val status: String = "Draft",
    val currency: String = "AED",
    val notes: String = "",
    val terms: String = "",
    val discountPercent: Double = 0.0,
    val taxPercent: Double = 5.0,
    val sections: List<PricingSection> = listOf(PricingSection()),
    val lines: List<GlassLine> = emptyList(),
    val charges: List<ChargeState> = ChargeState.defaults(),
    val customCharges: List<CustomCharge> = emptyList(),
    val inquiryId: String = "",
    val inquiryNumber: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Stock (raw sheet) kept for the optimization engine. maxSheets = 0 means unlimited. */
data class StockSheet(
    val id: String = newId(),
    val label: String = "6mm Clear 3300x2250",
    val thicknessMm: Int = 6,
    val color: String = "Clear",
    val widthMm: Int = 3300,
    val heightMm: Int = 2250,
    val maxSheets: Int = 0,
    val costPerSheet: Double = 0.0,
) {
    val materialKey: String get() = "${thicknessMm}mm|$color"
    val areaSqm: Double get() = widthMm * heightMm / 1_000_000.0
}

object ValidationLimits {
    const val MAX_PANEL_DIM_MM = 20_000
    const val MAX_QTY_PER_LINE = 100_000

    /** Blocking save errors for an inquiry (reference InquiryValidationRules, price-free). */
    fun validateInquiry(inq: Inquiry): List<String> {
        val errors = mutableListOf<String>()
        if (inq.customerName.isBlank()) errors += "Customer is required before saving the inquiry."
        if (inq.projectName.isBlank()) errors += "Project is required before saving the inquiry."
        errors += validateLines(inq.lines)
        return errors
    }

    fun validateLines(lines: List<GlassLine>): List<String> {
        val errors = mutableListOf<String>()
        lines.forEachIndexed { i, row ->
            if (row.isEmpty) return@forEachIndexed
            val n = i + 1
            if (row.w1 < 0 || row.h1 < 0 || row.w2 < 0 || row.h2 < 0 || row.qty < 0)
                errors += "Line $n: width, height and quantity cannot be negative."
            if (row.w1 > MAX_PANEL_DIM_MM || row.h1 > MAX_PANEL_DIM_MM ||
                row.w2 > MAX_PANEL_DIM_MM || row.h2 > MAX_PANEL_DIM_MM
            ) errors += "Line $n: panel dimension exceeds $MAX_PANEL_DIM_MM mm — verify units."
            if (row.qty > MAX_QTY_PER_LINE)
                errors += "Line $n: quantity exceeds $MAX_QTY_PER_LINE — split or verify the row."
        }
        return errors
    }

    fun validateProforma(pi: ProformaInvoice): List<String> {
        val errors = mutableListOf<String>()
        if (pi.customerName.isBlank()) errors += "Customer is required before saving the proforma invoice."
        if (pi.projectName.isBlank()) errors += "Project is required before saving the proforma invoice."
        errors += validateLines(pi.lines)
        return errors
    }
}
