package proglass.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import proglass.model.ChargeState
import proglass.model.CustomCharge
import proglass.model.GlassLine
import proglass.model.GlassTypes
import proglass.model.Inquiry
import proglass.model.SpecSection
import proglass.model.ProformaInvoice
import proglass.model.StockSheet
import proglass.model.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
fun yearStr(): String = SimpleDateFormat("yyyy", Locale.US).format(Date())

/**
 * On-device store. All user data lives in a single JSON document inside the
 * app sandbox (`filesDir/proglass-store.json`) — no network, no account,
 * no backend cost. Writes are atomic (tmp file + rename) and happen on the
 * IO dispatcher. State is exposed as Compose snapshot state so every
 * screen recomposes immediately after a save.
 */
class AppStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "proglass-store.json")

    var inquiries by mutableStateOf<List<Inquiry>>(emptyList())
        private set
    var proformas by mutableStateOf<List<ProformaInvoice>>(emptyList())
        private set
    var stocks by mutableStateOf<List<StockSheet>>(emptyList())
        private set
    var currency by mutableStateOf("AED")
        private set
    var defaultTaxPercent by mutableStateOf(5.0)
        private set
    var termsAccepted by mutableStateOf(false)
        private set
    // Company letterhead shown on A4 documents (blank = "ProGlass" fallback).
    var companyName by mutableStateOf("")
        private set
    var companyLocation by mutableStateOf("")
        private set
    var companyTrn by mutableStateOf("")
        private set
    var loaded by mutableStateOf(false)
        private set

    suspend fun load() {
        withContext(Dispatchers.IO) {
            if (!file.exists()) {
                seedDefaults()
                persistLocked()
            } else {
                runCatching {
                    val root = JSONObject(file.readText())
                    currency = root.optString("currency", "AED").ifBlank { "AED" }
                    defaultTaxPercent = root.optDouble("defaultTaxPercent", 5.0)
                    termsAccepted = root.optBoolean("termsAccepted", false)
                    companyName = root.optString("companyName")
                    companyLocation = root.optString("companyLocation")
                    companyTrn = root.optString("companyTrn")
                    inquiries = parseInquiries(root.optJSONArray("inquiries"))
                    proformas = parseProformas(root.optJSONArray("proformas"))
                    stocks = parseStocks(root.optJSONArray("stocks"))
                    if (stocks.isEmpty()) stocks = defaultStocks()
                }.onFailure {
                    // Corrupt/legacy file: start clean rather than crash-loop.
                    seedDefaults()
                }
            }
            loaded = true
        }
    }

    private fun seedDefaults() {
        inquiries = emptyList()
        proformas = emptyList()
        stocks = defaultStocks()
        currency = "AED"
        defaultTaxPercent = 5.0
        termsAccepted = false
        companyName = ""
        companyLocation = ""
        companyTrn = ""
    }

    fun defaultStocks(): List<StockSheet> = listOf(
        StockSheet(label = "6mm Clear 3300x2250", thicknessMm = 6, color = "Clear", widthMm = 3300, heightMm = 2250),
        StockSheet(label = "4mm Clear 3300x2250", thicknessMm = 4, color = "Clear", widthMm = 3300, heightMm = 2250),
        StockSheet(label = "6mm Clear 3210x2250", thicknessMm = 6, color = "Clear", widthMm = 3210, heightMm = 2250),
        StockSheet(label = "8mm Clear 3100x2200", thicknessMm = 8, color = "Clear", widthMm = 3100, heightMm = 2200),
        StockSheet(label = "8mm Bronze 3100x2200", thicknessMm = 8, color = "Bronze", widthMm = 3100, heightMm = 2200),
    )

    // ── Numbering: INQ-2026-001 / PI-2026-001, sequential per year ──────────
    private fun nextNumber(prefix: String, existing: List<String>, year: String): String {
        val pattern = Regex("^${prefix}-$year-(\\d+)$")
        var max = 0
        for (n in existing) pattern.matchEntire(n.trim())?.let { max = maxOf(max, it.groupValues[1].toIntOrNull() ?: 0) }
        return "%s-%s-%03d".format(prefix, year, max + 1)
    }

    fun nextInquiryNumber(): String = nextNumber("INQ", inquiries.map { it.number }, yearStr())
    fun nextProformaNumber(): String = nextNumber("PI", proformas.map { it.number }, yearStr())

    // ── Inquiries ────────────────────────────────────────────────────────────
    suspend fun saveInquiry(inq: Inquiry): Inquiry {
        val now = System.currentTimeMillis()
        val saved = inq.copy(
            number = inq.number.ifBlank { nextInquiryNumber() },
            receivedAt = inq.receivedAt.ifBlank { todayStr() },
            updatedAt = now,
            lines = inq.lines.mapIndexed { i, l -> l.copy(sort = i) },
        )
        inquiries = inquiries.filter { it.id != saved.id } + saved
        persist()
        return saved
    }

    suspend fun deleteInquiry(id: String) {
        inquiries = inquiries.filter { it.id != id }
        persist()
    }

    /** Clone as a brand-new Received inquiry (reference DuplicateAsync behaviour). */
    suspend fun duplicateInquiry(source: Inquiry): Inquiry =
        saveInquiry(
            source.copy(
                id = newId(), number = "", status = "Received",
                convertedPiNumber = "", updatedAt = System.currentTimeMillis(),
                lines = source.lines.map { it.copy(id = newId()) },
            )
        )

    /** Convert an inquiry's scope of supply into a draft proforma invoice. */
    suspend fun convertInquiryToProforma(inquiry: Inquiry): ProformaInvoice {
        val pi = ProformaInvoice(
            id = newId(),
            number = nextProformaNumber(),
            customerName = inquiry.customerName,
            customerLocation = inquiry.customerLocation,
            projectName = inquiry.projectName,
            projectDescription = inquiry.projectDescription,
            salesmanName = inquiry.salesmanName,
            date = todayStr(),
            status = "Draft",
            currency = currency,
            taxPercent = defaultTaxPercent,
            notes = inquiry.notes,
            sections = listOf(SpecSection(name = "Spec 1")),
            lines = inquiry.lines.map { it.copy(id = newId(), groupIndex = 0, price = 0.0) },
            inquiryId = inquiry.id,
            inquiryNumber = inquiry.number,
        )
        proformas = proformas + pi
        inquiries = inquiries.map {
            if (it.id == inquiry.id) it.copy(convertedPiNumber = pi.number, updatedAt = System.currentTimeMillis()) else it
        }
        persist()
        return pi
    }

    // ── Proforma invoices ────────────────────────────────────────────────────
    suspend fun saveProforma(pi: ProformaInvoice): ProformaInvoice {
        val saved = pi.copy(
            number = pi.number.ifBlank { nextProformaNumber() },
            date = pi.date.ifBlank { todayStr() },
            updatedAt = System.currentTimeMillis(),
            lines = pi.lines.mapIndexed { i, l -> l.copy(sort = i) },
        )
        proformas = proformas.filter { it.id != saved.id } + saved
        // keep the inquiry back-link fresh
        if (saved.inquiryId.isNotBlank()) {
            inquiries = inquiries.map {
                if (it.id == saved.inquiryId) it.copy(convertedPiNumber = saved.number) else it
            }
        }
        persist()
        return saved
    }

    suspend fun deleteProforma(id: String) {
        val gone = proformas.firstOrNull { it.id == id }
        proformas = proformas.filter { it.id != id }
        if (!gone?.inquiryId.isNullOrBlank()) {
            inquiries = inquiries.map {
                if (it.id == gone.inquiryId && it.convertedPiNumber == gone.number) it.copy(convertedPiNumber = "") else it
            }
        }
        persist()
    }

    suspend fun duplicateProforma(source: ProformaInvoice): ProformaInvoice =
        saveProforma(
            source.copy(
                id = newId(), number = "", status = "Draft",
                inquiryId = "", inquiryNumber = "", updatedAt = System.currentTimeMillis(),
                lines = source.lines.map { it.copy(id = newId()) },
            )
        )

    // ── Stocks & preferences ─────────────────────────────────────────────────
    suspend fun saveStock(stock: StockSheet) {
        stocks = stocks.filter { it.id != stock.id } + stock
        persist()
    }

    suspend fun deleteStock(id: String) {
        stocks = stocks.filter { it.id != id }
        persist()
    }

    suspend fun setTermsAccepted(accepted: Boolean) {
        termsAccepted = accepted
        persist()
    }

    suspend fun setCurrency(cur: String) {
        currency = cur.ifBlank { "AED" }
        persist()
    }

    suspend fun setDefaultTaxPercent(pct: Double) {
        defaultTaxPercent = pct.coerceIn(0.0, 100.0)
        persist()
    }

    suspend fun setCompany(name: String, location: String, trn: String) {
        companyName = name.trim()
        companyLocation = location.trim()
        companyTrn = trn.trim()
        persist()
    }

    // ── Persistence ──────────────────────────────────────────────────────────
    private suspend fun persist() = withContext(Dispatchers.IO) { persistLocked() }

    private fun persistLocked() {
        val root = JSONObject()
        root.put("version", 1)
        root.put("currency", currency)
        root.put("defaultTaxPercent", defaultTaxPercent)
        root.put("termsAccepted", termsAccepted)
        root.put("companyName", companyName)
        root.put("companyLocation", companyLocation)
        root.put("companyTrn", companyTrn)
        root.put("inquiries", inquiriesJson(inquiries))
        root.put("proformas", proformasJson(proformas))
        root.put("stocks", stocksJson(stocks))
        val tmp = File(file.parentFile, "proglass-store.tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    companion object {
        // ── JSON writing ─────────────────────────────────────────────────────
        fun linesJson(lines: List<GlassLine>): JSONArray = JSONArray().also { arr ->
            lines.forEach { l ->
                arr.put(JSONObject().apply {
                    put("id", l.id); put("glassRef", l.glassRef)
                    put("w1", l.w1); put("h1", l.h1); put("w2", l.w2); put("h2", l.h2)
                    put("qty", l.qty); put("groupIndex", l.groupIndex); put("sort", l.sort)
                    if (l.price > 0) put("price", l.price)
                })
            }
        }

        fun inquiriesJson(list: List<Inquiry>): JSONArray = JSONArray().also { arr ->
            list.forEach { q ->
                arr.put(JSONObject().apply {
                    put("id", q.id); put("number", q.number); put("reference", q.reference)
                    put("customerName", q.customerName); put("customerLocation", q.customerLocation)
                    put("projectName", q.projectName); put("projectDescription", q.projectDescription)
                    put("salesmanName", q.salesmanName); put("preparedBy", q.preparedBy)
                    put("status", q.status); put("priority", q.priority); put("notes", q.notes)
                    put("receivedAt", q.receivedAt); put("updatedAt", q.updatedAt)
                    put("convertedPiNumber", q.convertedPiNumber)
                    put("lines", linesJson(q.lines))
                })
            }
        }

        fun sectionsJson(list: List<SpecSection>): JSONArray = JSONArray().also { arr ->
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id); put("name", s.name); put("specLabel", s.specLabel)
                    put("glassType", s.glassType)
                    put("pane1Build", s.pane1Build); put("pane2Build", s.pane2Build)
                    put("spacer", s.spacer); put("interlayer", s.interlayer)
                    put("perimeterFactor", s.perimeterFactor)
                })
            }
        }

        fun chargesJson(list: List<ChargeState>): JSONArray = JSONArray().also { arr ->
            list.forEach { c ->
                arr.put(JSONObject().apply {
                    put("key", c.key); put("enabled", c.enabled); put("rate", c.rate)
                    put("sourceKey", c.sourceKey)
                    if (c.qtyOverride != null) put("qtyOverride", c.qtyOverride)
                })
            }
        }

        fun proformasJson(list: List<ProformaInvoice>): JSONArray = JSONArray().also { arr ->
            list.forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id); put("number", p.number)
                    put("customerName", p.customerName); put("customerLocation", p.customerLocation)
                    put("projectName", p.projectName); put("projectDescription", p.projectDescription)
                    put("salesmanName", p.salesmanName); put("date", p.date)
                    put("validityDays", p.validityDays); put("status", p.status); put("currency", p.currency)
                    put("notes", p.notes); put("terms", p.terms)
                    put("discountPercent", p.discountPercent); put("taxPercent", p.taxPercent)
                    put("sections", sectionsJson(p.sections)); put("lines", linesJson(p.lines))
                    put("charges", chargesJson(p.charges))
                    put("customCharges", JSONArray().also { ca ->
                        p.customCharges.forEach { c ->
                            ca.put(JSONObject().apply {
                                put("id", c.id); put("name", c.name); put("amount", c.amount); put("note", c.note)
                            })
                        }
                    })
                    put("inquiryId", p.inquiryId); put("inquiryNumber", p.inquiryNumber)
                    put("updatedAt", p.updatedAt)
                })
            }
        }

        fun stocksJson(list: List<StockSheet>): JSONArray = JSONArray().also { arr ->
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id); put("label", s.label); put("thicknessMm", s.thicknessMm)
                    put("color", s.color); put("widthMm", s.widthMm); put("heightMm", s.heightMm)
                    put("maxSheets", s.maxSheets); put("costPerSheet", s.costPerSheet)
                })
            }
        }

        // ── JSON reading ─────────────────────────────────────────────────────
        fun parseLines(arr: JSONArray?): List<GlassLine> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                GlassLine(
                    id = o.optString("id").ifBlank { newId() },
                    glassRef = o.optString("glassRef"),
                    w1 = o.optInt("w1"), h1 = o.optInt("h1"), w2 = o.optInt("w2"), h2 = o.optInt("h2"),
                    qty = o.optInt("qty", 1).let { if (it <= 0) 1 else it },
                    groupIndex = o.optInt("groupIndex"),
                    price = if (o.has("price")) o.optDouble("price", 0.0) else o.optDouble("rateOverride", 0.0),
                    sort = o.optInt("sort", i),
                )
            }.sortedBy { it.sort }
        }

        fun parseInquiries(arr: JSONArray?): List<Inquiry> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                Inquiry(
                    id = o.optString("id").ifBlank { newId() },
                    number = o.optString("number"),
                    reference = o.optString("reference", "Customer Inquiry"),
                    customerName = o.optString("customerName"),
                    customerLocation = o.optString("customerLocation"),
                    projectName = o.optString("projectName"),
                    projectDescription = o.optString("projectDescription"),
                    salesmanName = o.optString("salesmanName"),
                    preparedBy = o.optString("preparedBy"),
                    status = proglass.model.InquiryStatuses.normalize(o.optString("status")),
                    priority = o.optString("priority", "Normal"),
                    notes = o.optString("notes"),
                    receivedAt = o.optString("receivedAt"),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    convertedPiNumber = o.optString("convertedPiNumber"),
                    lines = parseLines(o.optJSONArray("lines")),
                )
            }
        }

        fun parseSections(arr: JSONArray?): List<SpecSection> {
            if (arr == null || arr.length() == 0) return listOf(SpecSection())
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                val gt = o.optString("glassType", GlassTypes.SGU)
                SpecSection(
                    id = o.optString("id").ifBlank { newId() },
                    name = o.optString("name", "Spec ${i + 1}"),
                    specLabel = o.optString("specLabel"),
                    glassType = if (gt in GlassTypes.ALL) gt else GlassTypes.SGU,
                    pane1Build = o.optString("pane1Build", o.optString("thicknessLabel", "6mm Clear FT")),
                    pane2Build = o.optString("pane2Build", "6mm Clear FT"),
                    spacer = o.optString("spacer", "12mm ASP"),
                    interlayer = o.optString("interlayer", "PVB"),
                    perimeterFactor = o.optInt("perimeterFactor", 2).let { if (it <= 0) 2 else it },
                )
            }
        }

        fun parseCharges(arr: JSONArray?): List<ChargeState> {
            val defaults = ChargeState.defaults().associateBy { it.key }.toMutableMap()
            if (arr != null) {
                (0 until arr.length()).forEach { i ->
                    val o = arr.optJSONObject(i) ?: return@forEach
                    val key = o.optString("key")
                    val base = defaults[key] ?: return@forEach
                    defaults[key] = base.copy(
                        enabled = o.optBoolean("enabled", false),
                        rate = o.optDouble("rate", base.rate),
                        sourceKey = o.optString("sourceKey", base.sourceKey),
                        qtyOverride = if (o.has("qtyOverride")) o.optDouble("qtyOverride") else null,
                    )
                }
            }
            return ChargeState.defaults().map { defaults[it.key] ?: it }
        }

        fun parseProformas(arr: JSONArray?): List<ProformaInvoice> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                val customs = o.optJSONArray("customCharges")
                ProformaInvoice(
                    id = o.optString("id").ifBlank { newId() },
                    number = o.optString("number"),
                    customerName = o.optString("customerName"),
                    customerLocation = o.optString("customerLocation"),
                    projectName = o.optString("projectName"),
                    projectDescription = o.optString("projectDescription"),
                    salesmanName = o.optString("salesmanName"),
                    date = o.optString("date"),
                    validityDays = o.optInt("validityDays", 30),
                    status = proglass.model.PiStatuses.normalize(o.optString("status")),
                    currency = o.optString("currency", "AED"),
                    notes = o.optString("notes"), terms = o.optString("terms"),
                    discountPercent = o.optDouble("discountPercent", 0.0),
                    taxPercent = o.optDouble("taxPercent", 5.0),
                    sections = parseSections(o.optJSONArray("sections")),
                    lines = parseLines(o.optJSONArray("lines")),
                    charges = parseCharges(o.optJSONArray("charges")),
                    customCharges = if (customs == null) emptyList() else (0 until customs.length()).map { j ->
                        val c = customs.optJSONObject(j) ?: JSONObject()
                        CustomCharge(c.optString("id").ifBlank { newId() }, c.optString("name"), c.optDouble("amount"), c.optString("note"))
                    },
                    inquiryId = o.optString("inquiryId"),
                    inquiryNumber = o.optString("inquiryNumber"),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                )
            }
        }

        fun parseStocks(arr: JSONArray?): List<StockSheet> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                StockSheet(
                    id = o.optString("id").ifBlank { newId() },
                    label = o.optString("label", "Stock sheet"),
                    thicknessMm = o.optInt("thicknessMm", 6),
                    color = o.optString("color"),
                    widthMm = o.optInt("widthMm", 3300),
                    heightMm = o.optInt("heightMm", 2250),
                    maxSheets = o.optInt("maxSheets", 0),
                    costPerSheet = o.optDouble("costPerSheet", 0.0),
                )
            }
        }
    }
}
