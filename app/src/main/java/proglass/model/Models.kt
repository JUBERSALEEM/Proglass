package proglass.model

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

/** Proforma direction: issued by us to a customer, or received from a supplier. */
object PiTypes {
    const val ISSUED = "Issued"
    const val RECEIVED = "Received"
    val ALL = listOf(ISSUED, RECEIVED)
    fun normalize(v: String?): String {
        val t = v?.trim().orEmpty()
        return ALL.firstOrNull { it.equals(t, true) } ?: ISSUED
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
 * [proglass.core.SqmCalc]), exactly like the desktop grid.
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
    /** Proforma only: manually entered Price per SQM for this row (0 = not entered yet). */
    val price: Double = 0.0,
    val sort: Int = 0,
) {
    /**
     * True only when the row carries no data at all. Qty and price count:
     * a row holding just a quantity (or just a price) is NOT empty and must
     * go through validation like any other row (Phase 2, DA-28).
     */
    val isEmpty: Boolean
        get() = glassRef.isBlank() && w1 == 0 && h1 == 0 && w2 == 0 && h2 == 0 &&
            qty == 0 && price == 0.0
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
    /** Linked saved company (see [Company]); blank = none. */
    val companyId: String = "",
    /** Specification groups: each spec renders as a heading ("Specification N: ...")
     *  with its glass lines underneath, exactly like the proforma Step 5 grid. */
    val specs: List<SpecSection> = listOf(SpecSection()),
    val lines: List<GlassLine> = emptyList(),
)

/** Standard glass catalogue options (Step 4 dropdowns). */
object GlassCatalog {
    /** Available sheet thicknesses (mm). */
    val THICKNESSES = listOf(3, 4, 5, 6, 8, 10, 12, 15, 19, 25)
    /** Glass colours, kept separate from thickness. */
    val COLORS = listOf("Clear", "Ultra Clear", "Bronze", "Grey", "Blue Green", "Green", "Black", "White", "Frosted")
    /** Spacer widths (mm) — standard IG unit widths, not sheet thicknesses. */
    val SPACER_SIZES = listOf(6, 8, 9, 10, 12, 14, 15, 16, 18, 20, 22, 24, 25)
    /** Spacer families (stored values), kept separate from size. */
    val SPACER_TYPES = listOf("Normal", "Black", "Warm Edge", "DPS", "Stainless", "TPS", "Foam")
    /** Dropdown display labels for spacer types (display -> stored value).
     *  The dropdown reads "Normal (Silver)" while specifications print
     *  just "ASP" (see SpecSection.spacer) — never "Silver ASP". */
    val SPACER_TYPE_OPTIONS = listOf(
        "Normal (Silver)" to "Normal",
        "Black" to "Black",
        "Warm Edge" to "Warm Edge",
        "DPS" to "DPS",
        "Stainless Steel" to "Stainless",
        "TPS (Thermo Plastic)" to "TPS",
        "Foam (Super Spacer)" to "Foam",
    )
    /** Laminate interlayers. */
    val INTERLAYERS = listOf("PVB", "SGP", "EVA")
    /** Pane finishes (stored values): Annealed plain glass, HS = heat
     *  strengthened (half temper), FT = fully tempered, HST = heat-soak
     *  tested tempered glass, "" (None) = no treatment noted. */
    val FINISHES = listOf("Annealed", "HS", "FT", "HST")
    /** Finish dropdown display labels (display -> stored value). */
    val FINISH_OPTIONS = listOf(
        "Annealed" to "Annealed",
        "Heat Strengthened (Half Temper)" to "HS",
        "FT (Full Temper)" to "FT",
        "Heat Soak Tested" to "HST",
        "None" to "",
    )

    fun paneBuild(thicknessMm: Int, color: String, finish: String): String =
        listOf("${thicknessMm}mm", color.trim(), finish.trim()).filter { it.isNotBlank() }.joinToString(" ")
}

/** Supported invoice currencies shown by the currency picker (code, name, symbol). */
data class CurrencyOption(val code: String, val name: String, val symbol: String) {
    val label: String get() = "$code $symbol · $name"
}

object Currencies {
    val ALL = listOf(
        CurrencyOption("AED", "UAE Dirham", "د.إ"),
        CurrencyOption("INR", "Indian Rupee", "₹"),
        CurrencyOption("USD", "US Dollar", "$"),
        CurrencyOption("EUR", "Euro", "€"),
        CurrencyOption("GBP", "British Pound", "£"),
        CurrencyOption("SAR", "Saudi Riyal", "﷼"),
        CurrencyOption("KWD", "Kuwaiti Dinar", "د.ك"),
        CurrencyOption("QAR", "Qatari Riyal", "﷼"),
        CurrencyOption("OMR", "Omani Rial", "﷼"),
        CurrencyOption("PKR", "Pakistani Rupee", "₨"),
        CurrencyOption("BDT", "Bangladeshi Taka", "৳"),
        CurrencyOption("LKR", "Sri Lankan Rupee", "Rs"),
        CurrencyOption("EGP", "Egyptian Pound", "£"),
        CurrencyOption("ZAR", "South African Rand", "R"),
    )

    fun byCode(code: String): CurrencyOption? = ALL.firstOrNull { it.code.equals(code.trim(), true) }
    fun symbol(code: String): String = byCode(code)?.symbol ?: code.uppercase()
    fun label(code: String): String = byCode(code)?.label ?: code.uppercase()
    fun normalize(code: String?): String {
        val t = code?.trim()?.uppercase().orEmpty()
        return if (ALL.any { it.code == t }) t else t.ifBlank { "AED" }
    }
}

/**
 * Step 4 "Spec Generator" section — one spec per Step 5 group. There is
 * NO per-SQM price calculation here any more: the pane builds below only
 * generate the specification label (printed as the group banner in the
 * A4 document). Prices are entered manually per row in Step 5, and
 * Step 6 charges are manual-rate inputs.
 */
data class SpecSection(
    val id: String = newId(),
    val name: String = "Spec 1",
    /** Manual label override; blank = use [generatedSpecLabel]. */
    val specLabel: String = "",
    val glassType: String = GlassTypes.SGU,
    // Pane builds are structured: thickness (mm), colour and finish are
    // separate fields, selected from dropdowns (see [GlassCatalog]).
    val pane1ThicknessMm: Int = 6,
    val pane1Color: String = "Clear",
    val pane1Finish: String = "FT",
    val pane2ThicknessMm: Int = 6,
    val pane2Color: String = "Clear",
    val pane2Finish: String = "FT",
    // Spacer is its own section: size (mm) and family are separate fields.
    val spacerSizeMm: Int = 12,
    val spacerType: String = "Normal",
    /** Laminate interlayer (LAM / DGU+LAM). */
    val interlayerType: String = "PVB",
    /** Linear-metre perimeter factor used by Step 6 LM charges. */
    val perimeterFactor: Int = 2,
) {
    /** Outer / single pane build, e.g. "6mm Clear FT". */
    val pane1Build: String get() = GlassCatalog.paneBuild(pane1ThicknessMm, pane1Color, pane1Finish)

    /** Inner pane build (DGU/LAM) or laminated pane build (DGU+LAM). */
    val pane2Build: String get() = GlassCatalog.paneBuild(pane2ThicknessMm, pane2Color, pane2Finish)

    /**
     * Air spacer as printed in specifications: Normal (Silver) prints
     * simply as "ASP" (e.g. "12mm ASP"), Black as "12mm Black ASP",
     * Warm Edge / DPS keep their family name.
     */
    val spacer: String get() = when (spacerType) {
        "Black" -> "${spacerSizeMm}mm Black ASP"
        "Warm Edge" -> "${spacerSizeMm}mm Warm Edge"
        "DPS" -> "${spacerSizeMm}mm DPS"
        "Stainless" -> "${spacerSizeMm}mm SS"
        "TPS" -> "${spacerSizeMm}mm TPS"
        "Foam" -> "${spacerSizeMm}mm Foam"
        else -> "${spacerSizeMm}mm ASP"
    }

    /** Interlayer for LAM / DGU+LAM, e.g. "PVB". */
    val interlayer: String get() = interlayerType

    /** Specification label auto-generated from the pane builds. */
    val generatedSpecLabel: String
        get() = when (glassType) {
            GlassTypes.DGU -> listOf(pane1Build, spacer, pane2Build)
            GlassTypes.LAM -> listOf(pane1Build, interlayer, pane2Build)
            GlassTypes.DGU_LAM -> listOf(pane1Build, spacer, pane2Build, interlayer, pane2Build)
            else -> listOf(pane1Build)
        }.filter { it.isNotBlank() }.joinToString(" + ")

    /** Label shown in Step 5 group banners and the A4 document. */
    val displaySpecLabel: String
        get() = specLabel.ifBlank { generatedSpecLabel }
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
    val sections: List<SpecSection> = listOf(SpecSection()),
    val lines: List<GlassLine> = emptyList(),
    val charges: List<ChargeState> = ChargeState.defaults(),
    val customCharges: List<CustomCharge> = emptyList(),
    val inquiryId: String = "",
    val inquiryNumber: String = "",
    /** Linked saved company (see [Company]); blank = none. */
    val companyId: String = "",
    /** [PiTypes]: Issued = we issued it to a customer; Received = the glass
     *  company's PI recorded against our inquiry (prices entered manually). */
    val piType: String = PiTypes.ISSUED,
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
    // Double math from the start: Int multiplication overflows for large
    // sheet sizes (Phase 2, numeric integrity).
    val areaSqm: Double get() = widthMm.toDouble() * heightMm.toDouble() / 1_000_000.0
}

object ValidationLimits {
    const val MAX_PANEL_DIM_MM = 20_000
    const val MAX_QTY_PER_LINE = 100_000

    /** Permitted percentage range for discount/tax (Phase 2, DA-04). */
    const val MIN_PERCENT = 0.0
    const val MAX_PERCENT = 100.0

    /**
     * Blocking save errors for an inquiry (reference InquiryValidationRules, price-free).
     * [others] = (id → number) of existing documents, for the uniqueness check (DA-14);
     * blank numbers are auto-assigned at save and never collide.
     */
    fun validateInquiry(inq: Inquiry, others: List<Pair<String, String>> = emptyList()): List<String> {
        val errors = mutableListOf<String>()
        if (inq.customerName.isBlank()) errors += "Customer is required before saving the inquiry."
        if (inq.projectName.isBlank()) errors += "Project is required before saving the inquiry."
        if (isDuplicateNumber(inq.number, inq.id, others))
            errors += "Inquiry number ${inq.number.trim()} is already used by another inquiry — choose a different number."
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
            // Manual price: finite and non-negative (zero = not entered yet, allowed).
            if (!row.price.isFinite() || row.price < 0.0)
                errors += "Line $n: price must be a valid number of 0 or more."
        }
        return errors
    }

    fun validateProforma(pi: ProformaInvoice, others: List<Pair<String, String>> = emptyList()): List<String> {
        val errors = mutableListOf<String>()
        if (pi.customerName.isBlank()) errors += "Customer is required before saving the proforma invoice."
        if (pi.projectName.isBlank()) errors += "Project is required before saving the proforma invoice."
        if (isDuplicateNumber(pi.number, pi.id, others))
            errors += "Proforma number ${pi.number.trim()} is already used by another proforma invoice — choose a different number."
        errors += validatePercents(pi.discountPercent, pi.taxPercent)
        errors += validateCharges(pi.charges, pi.customCharges)
        errors += validateLines(pi.lines)
        return errors
    }

    /** Blocking save errors for a local purchase order (same money rules as PI). */
    fun validateLpo(lpo: LocalPurchaseOrder, others: List<Pair<String, String>> = emptyList()): List<String> {
        val errors = mutableListOf<String>()
        if (lpo.supplierName.isBlank()) errors += "Supplier name is required."
        if (isDuplicateNumber(lpo.number, lpo.id, others))
            errors += "LPO number ${lpo.number.trim()} is already used by another purchase order — choose a different number."
        errors += validatePercents(lpo.discountPercent, lpo.taxPercent)
        errors += validateCharges(lpo.charges, lpo.customCharges)
        errors += validateLines(lpo.lines)
        return errors
    }

    /**
     * Discount/tax bounds (DA-04): finite and within 0..100. Invalid values
     * are rejected with an error — never silently clamped at entry. (The
     * calculator additionally guards legacy stored values; see InputSafety.)
     */
    private fun validatePercents(discountPercent: Double, taxPercent: Double): List<String> {
        val errors = mutableListOf<String>()
        if (!discountPercent.isFinite() || discountPercent < MIN_PERCENT || discountPercent > MAX_PERCENT)
            errors += "Discount must be between $MIN_PERCENT% and $MAX_PERCENT%."
        if (!taxPercent.isFinite() || taxPercent < MIN_PERCENT || taxPercent > MAX_PERCENT)
            errors += "Tax must be between $MIN_PERCENT% and $MAX_PERCENT%."
        return errors
    }

    /** Enabled charge rates / quantity overrides and custom amounts: finite, ≥ 0. */
    private fun validateCharges(charges: List<ChargeState>, custom: List<CustomCharge>): List<String> {
        val errors = mutableListOf<String>()
        if (charges.any { it.enabled && (!it.rate.isFinite() || it.rate < 0.0) })
            errors += "Charge rates must be valid numbers of 0 or more."
        if (charges.any { it.qtyOverride != null && (!it.qtyOverride.isFinite() || it.qtyOverride < 0.0) })
            errors += "Charge quantities must be valid numbers of 0 or more."
        if (custom.any { !it.amount.isFinite() || it.amount < 0.0 })
            errors += "Additional charges must be valid numbers of 0 or more."
        return errors
    }

    /** Trimmed, case-insensitive duplicate check against other documents (DA-14). */
    private fun isDuplicateNumber(number: String, selfId: String, others: List<Pair<String, String>>): Boolean {
        val target = number.trim()
        if (target.isEmpty()) return false
        return others.any { it.first != selfId && it.second.trim().equals(target, ignoreCase = true) }
    }
}

/** Saved-company types (master data, like the reference SavedCompany). */
object CompanyTypes {
    const val SUPPLIER = "Supplier"
    const val CUSTOMER = "Customer"
    const val BOTH = "Both"
    val ALL = listOf(SUPPLIER, CUSTOMER, BOTH)
    fun normalize(v: String?): String {
        val t = v?.trim().orEmpty()
        return ALL.firstOrNull { it.equals(t, true) } ?: BOTH
    }
}

/**
 * A saved company the app user deals with — a glass supplier, a customer,
 * or both. Inquiries, proformas and LPOs link to a company (`companyId`);
 * the company page then lists every document raised under it plus its
 * contacts / customer list.
 */
data class Company(
    val id: String = newId(),
    val name: String = "",
    val type: String = CompanyTypes.BOTH,
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val location: String = "",
    val trn: String = "",
    val notes: String = "",
    val usageCount: Int = 0,
    val lastUsedAt: Long = 0L,
) {
    val isValid: Boolean get() = name.isNotBlank()
}

/** The app user's own profile (My Profile page). Used on LPOs and documents. */
data class UserProfile(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val designation: String = "",
    val companyName: String = "",
    val companyLocation: String = "",
    val companyTrn: String = "",
    val address: String = "",
)

/** LPO lifecycle. */
object LpoStatuses {
    val ALL = listOf("Draft", "Sent", "Confirmed", "Delivered", "Cancelled")
    fun normalize(v: String?): String {
        val t = v?.trim().orEmpty()
        return ALL.firstOrNull { it.equals(t, true) } ?: t.ifBlank { "Draft" }
    }
}

/** Returned when a PI is converted to LPO without terms; user-editable. */
const val LPO_DEFAULT_TERMS = """1. Confirmation
Please confirm acceptance of this Local Purchase Order (LPO) by returning a signed copy or replying by email.
2. Delivery
Supply the goods described above to the delivery address within the agreed lead time from confirmation.
3. Pricing
Prices are firm and inclusive of all charges stated in this order unless otherwise agreed in writing.
4. Documents
Supplier invoice must quote this LPO number. Copies of delivery note / test certificates to accompany the goods where applicable.
5. Payment
Payment as per agreed credit terms from receipt of supplier invoice and delivery documents."""

data class LocalPurchaseOrder(
    val id: String = newId(),
    val number: String = "",           // LPO-YYYY-###
    val date: String = "",             // yyyy-MM-dd
    val status: String = "Draft",
    val currency: String = "AED",
    // Supplier (the glass company we order from)
    val supplierCompanyId: String = "",
    val supplierName: String = "",
    val supplierLocation: String = "",
    val supplierTrn: String = "",
    val supplierContact: String = "",
    // Buyer (us — the app user / our company)
    val buyerName: String = "",
    val buyerCompany: String = "",
    val buyerPhone: String = "",
    val buyerEmail: String = "",
    val buyerTrn: String = "",
    // Source documents
    val piId: String = "",
    val piNumber: String = "",
    val inquiryNumber: String = "",
    val projectName: String = "",
    val projectDescription: String = "",
    val preparedBy: String = "",
    val discountPercent: Double = 0.0,
    val taxPercent: Double = 5.0,
    val notes: String = "",
    val terms: String = "",
    val sections: List<SpecSection> = listOf(SpecSection()),
    val lines: List<GlassLine> = emptyList(),
    val charges: List<ChargeState> = ChargeState.defaults(),
    val customCharges: List<CustomCharge> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
