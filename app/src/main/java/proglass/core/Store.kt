package proglass.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import proglass.model.ChargeState
import proglass.model.CustomCharge
import proglass.model.GlassLine
import proglass.model.GlassTypes
import proglass.model.Company
import proglass.model.CompanyTypes
import proglass.model.Inquiry
import proglass.model.LocalPurchaseOrder
import proglass.model.LpoStatuses
import proglass.model.PiTypes
import proglass.model.UserProfile
import proglass.model.SpecSection
import proglass.model.ProformaInvoice
import proglass.model.StockSheet
import proglass.model.newId
import kotlinx.coroutines.CancellationException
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
 *
 * Phase 1 (DA-01/DA-02, RB-09): all file I/O is delegated to [StoreFile] —
 * writes are serialised under a mutex (payload built inside the lock, so
 * the newest state always wins), flushed + fsynced, then atomically renamed
 * over the live file; the previous document is kept as a last-known-good
 * backup; a corrupt live file is quarantined (preserved, never silently
 * destroyed) and loading falls back to the backup before ever seeding
 * fresh. See [StoreFile] for the on-disk layout. Older files (schema
 * version 1, written but previously never read) load unchanged — parsing
 * below is untouched by Phase 1.
 */
class AppStore(context: Context) {
    /** Crash-safe persistence engine backing this store (Phase 1). */
    private val storeFile = StoreFile(context.applicationContext.filesDir, "proglass-store.json")

    /** The live store document (diagnostics; all I/O goes via [storeFile]). */
    val file: File get() = storeFile.file

    /**
     * Set when [load] recovered from the backup copy or found corrupt data
     * that had to be quarantined (Phase 1, DA-01). Surfaced once by the
     * root UI (see MainActivity) until the user acknowledges it — never
     * shown repeatedly on recomposition. Corrupt files are preserved on
     * disk — see [StoreFile.LoadOutcome.quarantined].
     */
    var loadWarning by mutableStateOf<String?>(null)
        private set

    /** True when [loadWarning] describes a successful backup recovery. */
    var loadWarningRecovered by mutableStateOf(false)
        private set

    /** User has seen and dismissed the current [loadWarning]. */
    var loadWarningAcknowledged by mutableStateOf(false)
        private set

    fun acknowledgeLoadWarning() {
        loadWarningAcknowledged = true
    }

    /**
     * User-readable message when the last persist failed (storage error);
     * null after any successful save. Editor "saved" popups are gated on
     * this so a failed save is never reported as a success.
     */
    var saveError by mutableStateOf<String?>(null)
        private set

    fun acknowledgeSaveError() {
        saveError = null
    }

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
    var companies by mutableStateOf<List<Company>>(emptyList())
        private set
    var lpos by mutableStateOf<List<LocalPurchaseOrder>>(emptyList())
        private set
    var userProfile by mutableStateOf(UserProfile())
        private set
    /** "Clay" (claymorphism) or "Business" (flat professional) — kept separate. */
    var themeMode by mutableStateOf("Clay")
        private set

    /**
     * Persisted document-number high-water marks, keyed "PREFIX-YEAR"
     * (Phase 2, DA-14). Numbers are never reused, even after the
     * highest-numbered document is deleted. See [DocNumbers].
     */
    private var numberHighWater = mutableMapOf<String, Int>()

    suspend fun load() {
        withContext(Dispatchers.IO) {
            // Phase 1 (DA-01): never silently wipe. StoreFile tries the live
            // file, then the last-known-good backup (restoring the live file
            // from it); only when nothing parses are files quarantined —
            // preserved on disk, never deleted — and a fresh store seeded.
            // Parsing itself (applyRoot + the parse* helpers) is unchanged,
            // so older files still load exactly as before.
            // The parse lambda applies the document as a trial: structural
            // failures (not just JSON syntax) also fall back to the backup.
            // applyRoot assigns every field unconditionally, so a failed
            // trial leaves no half-applied state behind.
            when (val outcome = storeFile.load { text -> JSONObject(text).also { applyRoot(it) } }) {
                is StoreFile.LoadOutcome.Empty -> {
                    if (outcome.quarantined.isNotEmpty()) {
                        loadWarningRecovered = false
                        loadWarning = "The saved data file was damaged and could not be read, " +
                            "so your previous documents could not be loaded. The damaged file has been " +
                            "kept safely on this device for recovery, and the app has started with a fresh store."
                    }
                    seedDefaults()
                    persist()
                }
                is StoreFile.LoadOutcome.Loaded -> {
                    // State was already applied by the trial parse above.
                    if (outcome.fromBackup) {
                        loadWarningRecovered = true
                        loadWarning = "The saved data file on this device was damaged and could not be read. " +
                            "Your business data was recovered automatically from the backup copy, and the " +
                            "damaged file has been kept safely on this device. Please check that your " +
                            "documents look complete."
                    }
                }
            }
            loaded = true
        }
    }

    /**
     * Applies a parsed document to in-memory state. Every field is assigned
     * unconditionally, so a failure mid-way cannot leave a half-applied
     * state behind (the caller falls back to the backup, and seeding on the
     * Empty path overwrites everything anyway).
     */
    private fun applyRoot(root: JSONObject) {
        // Schema gate (Phase 2, DA-31): an unsupported future/corrupt version
        // throws here and takes the Phase 1 backup-based recovery path
        // instead of being silently misread. Missing version = legacy v1.
        InputSafety.requireSupportedSchemaVersion(
            hasVersion = root.has("version"),
            version = if (root.has("version")) root.opt("version") else null,
        )
        currency = root.optString("currency", "AED").ifBlank { "AED" }
        defaultTaxPercent = root.optDouble("defaultTaxPercent", 5.0)
        termsAccepted = root.optBoolean("termsAccepted", false)
        companyName = root.optString("companyName")
        companyLocation = root.optString("companyLocation")
        companyTrn = root.optString("companyTrn")
        inquiries = parseInquiries(requiredArray(root, "inquiries"))
        proformas = parseProformas(requiredArray(root, "proformas"))
        // DA-15: a present-but-empty stocks list is the user's deliberate
        // choice and stays empty; defaults seed only when never initialised.
        stocks = InputSafety.stocksOnLoad(
            hasStocksKey = root.has("stocks"),
            parsed = parseStocks(requiredArray(root, "stocks")),
            defaults = { defaultStocks() },
        )
        companies = parseCompanies(requiredArray(root, "companies"))
        lpos = parseLpos(requiredArray(root, "lpos"))
        userProfile = parseProfile(requiredObject(root, "userProfile"))
        themeMode = root.optString("themeMode", "Clay").let { if (it == "Business") "Business" else "Clay" }
        // Document-number high-water marks (DA-14): persisted counter when
        // present, always bumped to cover existing numbers (legacy files
        // without the counter derive it here, so numbers are never reused).
        numberHighWater = mutableMapOf()
        root.optJSONObject("numberSeq")?.let { seq ->
            for (k in seq.keys()) numberHighWater[k] = seq.optInt(k)
        }
        DocNumbers.bumpFromNumbers(
            numberHighWater,
            inquiries.map { it.number } + proformas.map { it.number } + lpos.map { it.number },
        )
    }

    /**
     * Strict section reader (DA-31): a present-but-wrong-type section throws
     * (→ backup/quarantine recovery) instead of silently reading as empty
     * and wiping that part of the user's data.
     */
    private fun requiredArray(root: JSONObject, key: String): JSONArray? {
        if (!root.has(key)) return null
        val v = root.opt(key)
        if (v is JSONArray) return v
        throw IllegalArgumentException("Store field '$key' is not an array")
    }

    private fun requiredObject(root: JSONObject, key: String): JSONObject? {
        if (!root.has(key)) return null
        val v = root.opt(key)
        if (v is JSONObject) return v
        throw IllegalArgumentException("Store field '$key' is not an object")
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
        companies = emptyList()
        lpos = emptyList()
        userProfile = UserProfile()
        themeMode = "Clay"
        numberHighWater = mutableMapOf()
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
        // High-water allocation (DA-14): never reuses a number — not after
        // deletion of the highest document, not past manually typed numbers.
        val seq = DocNumbers.nextSeq(prefix, year, existing, numberHighWater)
        numberHighWater[DocNumbers.key(prefix, year)] = seq
        return DocNumbers.format(prefix, year, seq)
    }

    fun nextInquiryNumber(): String = nextNumber("INQ", inquiries.map { it.number }, yearStr())
    fun nextProformaNumber(): String = nextNumber("PI", proformas.map { it.number }, yearStr())
    fun nextLpoNumber(): String = nextNumber("LPO", lpos.map { it.number }, yearStr())

    // ── Inquiries ────────────────────────────────────────────────────────────
    suspend fun saveInquiry(inq: Inquiry): Inquiry {
        val now = System.currentTimeMillis()
        val saved = inq.copy(
            number = inq.number.ifBlank { nextInquiryNumber() },
            receivedAt = inq.receivedAt.ifBlank { todayStr() },
            updatedAt = now,
            lines = inq.lines.mapIndexed { i, l -> l.copy(sort = i) },
        )
        // Defence in depth (DA-14): editors validate first; never persist a duplicate number.
        require(!DocNumbers.findDuplicate(saved.number, saved.id, inquiries.map { it.id to it.number })) {
            "Inquiry number ${saved.number} already exists."
        }
        inquiries = inquiries.filter { it.id != saved.id } + saved
        if (saved.companyId.isNotBlank()) touchCompany(saved.companyId)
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
            sections = inquiry.specs.ifEmpty { listOf(SpecSection()) }.map { it.copy(id = newId()) },
            lines = inquiry.lines.map { it.copy(id = newId(), price = 0.0) },
            inquiryId = inquiry.id,
            inquiryNumber = inquiry.number,
            companyId = inquiry.companyId,
            piType = PiTypes.RECEIVED,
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
        // Defence in depth (DA-14): editors validate first; never persist a duplicate number.
        require(!DocNumbers.findDuplicate(saved.number, saved.id, proformas.map { it.id to it.number })) {
            "Proforma number ${saved.number} already exists."
        }
        proformas = proformas.filter { it.id != saved.id } + saved
        if (saved.companyId.isNotBlank()) touchCompany(saved.companyId)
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

    // ── Companies (saved master data) ──────────────────────────────────────
    fun companyById(id: String): Company? = companies.firstOrNull { it.id == id }

    suspend fun saveCompany(company: Company): Company {
        val saved = company.copy(
            name = company.name.trim(),
            type = CompanyTypes.normalize(company.type),
        )
        companies = companies.filter { it.id != saved.id } + saved
        persist()
        return saved
    }

    suspend fun deleteCompany(id: String) {
        companies = companies.filter { it.id != id }
        persist()
    }

    /** Bump usage counters (reference SavedCompany behaviour) — no persist needed. */
    private fun touchCompany(id: String) {
        val now = System.currentTimeMillis()
        companies = companies.map {
            if (it.id == id) it.copy(usageCount = it.usageCount + 1, lastUsedAt = now) else it
        }
    }

    // ── User profile ─────────────────────────────────────────────────────────
    suspend fun setThemeMode(mode: String) {
        themeMode = if (mode == "Business") "Business" else "Clay"
        persist()
    }

    suspend fun setUserProfile(profile: UserProfile) {
        userProfile = profile
        persist()
    }

    // ── Local Purchase Orders ────────────────────────────────────────────────
    suspend fun saveLpo(lpo: LocalPurchaseOrder): LocalPurchaseOrder {
        val saved = lpo.copy(
            number = lpo.number.ifBlank { nextLpoNumber() },
            date = lpo.date.ifBlank { todayStr() },
            status = LpoStatuses.normalize(lpo.status),
            updatedAt = System.currentTimeMillis(),
            lines = lpo.lines.mapIndexed { i, l -> l.copy(sort = i) },
        )
        // Defence in depth (DA-14): editors validate first; never persist a duplicate number.
        require(!DocNumbers.findDuplicate(saved.number, saved.id, lpos.map { it.id to it.number })) {
            "LPO number ${saved.number} already exists."
        }
        lpos = lpos.filter { it.id != saved.id } + saved
        if (saved.supplierCompanyId.isNotBlank()) touchCompany(saved.supplierCompanyId)
        persist()
        return saved
    }

    suspend fun deleteLpo(id: String) {
        lpos = lpos.filter { it.id != id }
        persist()
    }

    /**
     * Create an LPO from a proforma invoice: a priced snapshot of the PI
     * (Step 5 lines + Step 6 charges). Supplier comes from the PI's linked
     * company (or its customer fields); buyer comes from My Profile.
     * Used after the order is confirmed — the PI converts into an LPO.
     */
    suspend fun createLpoFromPi(pi: ProformaInvoice): LocalPurchaseOrder {
        val company = companyById(pi.companyId)
        val profile = userProfile
        val lpo = LocalPurchaseOrder(
            id = newId(),
            number = nextLpoNumber(),
            date = todayStr(),
            status = "Draft",
            currency = pi.currency.ifBlank { currency },
            supplierCompanyId = pi.companyId,
            supplierName = company?.name?.ifBlank { pi.customerName } ?: pi.customerName,
            supplierLocation = company?.location?.ifBlank { pi.customerLocation } ?: pi.customerLocation,
            supplierTrn = company?.trn.orEmpty(),
            supplierContact = company?.contactPerson.orEmpty(),
            buyerName = profile.name,
            buyerCompany = profile.companyName,
            buyerPhone = profile.phone,
            buyerEmail = profile.email,
            buyerTrn = profile.companyTrn,
            piId = pi.id,
            piNumber = pi.number,
            inquiryNumber = pi.inquiryNumber,
            projectName = pi.projectName,
            projectDescription = pi.projectDescription,
            preparedBy = profile.name.ifBlank { pi.salesmanName },
            discountPercent = pi.discountPercent,
            taxPercent = pi.taxPercent,
            notes = pi.notes,
            terms = proglass.model.LPO_DEFAULT_TERMS,
            sections = pi.sections.map { it.copy(id = newId()) },
            lines = pi.lines.map { it.copy(id = newId()) },
            charges = pi.charges,
            customCharges = pi.customCharges,
        )
        lpos = lpos + lpo
        if (lpo.supplierCompanyId.isNotBlank()) touchCompany(lpo.supplierCompanyId)
        persist()
        return lpo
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
    /**
     * Persists current state. On failure the error is recorded in
     * [saveError] (user-readable, no stack trace) instead of propagating:
     * list actions must not crash the app, and editor "saved" popups are
     * gated on [saveError] so a failed save is never shown as a success.
     * A successful save clears [saveError]. Previous on-disk data (live
     * file + last-known-good backup) is untouched by a failed persist —
     * see [StoreFile]. Cancellation is always rethrown.
     */
    private suspend fun persist() {
        try {
            withContext(Dispatchers.IO) { persistLocked() }
            saveError = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            saveError = "Your changes could not be saved on this device. " +
                "Your previously saved data is unchanged. Please check that the device " +
                "has free storage space, then try saving again."
        }
    }

    /**
     * Saves current state through [StoreFile] (Phase 1, DA-02/RB-09):
     * writes are serialised under a mutex, the JSON payload is built
     * *inside* the lock so the newest state always wins (no lost updates),
     * the previous document is kept as the last-known-good backup, and the
     * replacement is atomic + fsynced — an interrupted write leaves the
     * previous good document in place. I/O failures propagate to [persist]
     * (after the tmp file has been cleaned up), which records them in
     * [saveError] for the UI instead of crashing.
     */
    private suspend fun persistLocked() {
        storeFile.saveAtomically { buildRoot().toString() }
    }

    private fun buildRoot(): JSONObject {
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
        root.put("companies", companiesJson(companies))
        root.put("lpos", lposJson(lpos))
        root.put("userProfile", profileJson(userProfile))
        root.put("themeMode", themeMode)
        root.put("numberSeq", JSONObject().apply {
            numberHighWater.forEach { (k, v) -> put(k, v) }
        })
        return root
    }

    companion object {
        /**
         * Identity-bearing records (documents, companies, stocks) must carry
         * an id (DA-31): a blank id means structural corruption — throw so the
         * Phase 1 recovery path (backup → quarantine) engages, instead of
         * silently regenerating an id and breaking every link to the record.
         * (Glass lines/sections keep lenient regeneration: their ids are
         * internal-only and every app writer always wrote them.)
         */
        fun requireId(o: JSONObject, what: String): String =
            o.optString("id").ifBlank {
                throw IllegalArgumentException("$what record is missing its id")
            }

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
                    put("companyId", q.companyId)
                    put("specs", sectionsJson(q.specs))
                    put("lines", linesJson(q.lines))
                })
            }
        }

        fun sectionsJson(list: List<SpecSection>): JSONArray = JSONArray().also { arr ->
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id); put("name", s.name); put("specLabel", s.specLabel)
                    put("glassType", s.glassType)
                    put("pane1ThicknessMm", s.pane1ThicknessMm); put("pane1Color", s.pane1Color); put("pane1Finish", s.pane1Finish)
                    put("pane2ThicknessMm", s.pane2ThicknessMm); put("pane2Color", s.pane2Color); put("pane2Finish", s.pane2Finish)
                    put("spacerSizeMm", s.spacerSizeMm); put("spacerType", s.spacerType)
                    put("interlayerType", s.interlayerType)
                    // Legacy strings kept for downgrade safety / external tools.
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
                    put("companyId", p.companyId); put("piType", p.piType)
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
        fun companiesJson(list: List<Company>): JSONArray = JSONArray().also { arr ->
            list.forEach { c ->
                arr.put(JSONObject().apply {
                    put("id", c.id); put("name", c.name); put("type", c.type)
                    put("contactPerson", c.contactPerson); put("phone", c.phone); put("email", c.email)
                    put("location", c.location); put("trn", c.trn); put("notes", c.notes)
                    put("usageCount", c.usageCount); put("lastUsedAt", c.lastUsedAt)
                })
            }
        }

        fun profileJson(p: UserProfile): JSONObject = JSONObject().apply {
            put("name", p.name); put("phone", p.phone); put("email", p.email)
            put("designation", p.designation); put("companyName", p.companyName)
            put("companyLocation", p.companyLocation); put("companyTrn", p.companyTrn)
            put("address", p.address)
        }

        fun lposJson(list: List<LocalPurchaseOrder>): JSONArray = JSONArray().also { arr ->
            list.forEach { l ->
                arr.put(JSONObject().apply {
                    put("id", l.id); put("number", l.number); put("date", l.date)
                    put("status", l.status); put("currency", l.currency)
                    put("supplierCompanyId", l.supplierCompanyId); put("supplierName", l.supplierName)
                    put("supplierLocation", l.supplierLocation); put("supplierTrn", l.supplierTrn)
                    put("supplierContact", l.supplierContact)
                    put("buyerName", l.buyerName); put("buyerCompany", l.buyerCompany)
                    put("buyerPhone", l.buyerPhone); put("buyerEmail", l.buyerEmail); put("buyerTrn", l.buyerTrn)
                    put("piId", l.piId); put("piNumber", l.piNumber); put("inquiryNumber", l.inquiryNumber)
                    put("projectName", l.projectName); put("projectDescription", l.projectDescription)
                    put("preparedBy", l.preparedBy)
                    put("discountPercent", l.discountPercent); put("taxPercent", l.taxPercent)
                    put("notes", l.notes); put("terms", l.terms)
                    put("sections", sectionsJson(l.sections)); put("lines", linesJson(l.lines))
                    put("charges", chargesJson(l.charges))
                    put("customCharges", JSONArray().also { ca ->
                        l.customCharges.forEach { c ->
                            ca.put(JSONObject().apply {
                                put("id", c.id); put("name", c.name); put("amount", c.amount); put("note", c.note)
                            })
                        }
                    })
                    put("createdAt", l.createdAt); put("updatedAt", l.updatedAt)
                })
            }
        }

        fun parseCompanies(arr: JSONArray?): List<Company> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                Company(
                    id = requireId(o, "company"),
                    name = o.optString("name"),
                    type = CompanyTypes.normalize(o.optString("type")),
                    contactPerson = o.optString("contactPerson"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    location = o.optString("location"),
                    trn = o.optString("trn"),
                    notes = o.optString("notes"),
                    usageCount = o.optInt("usageCount"),
                    lastUsedAt = o.optLong("lastUsedAt"),
                )
            }
        }

        fun parseProfile(o: JSONObject?): UserProfile {
            if (o == null) return UserProfile()
            return UserProfile(
                name = o.optString("name"), phone = o.optString("phone"), email = o.optString("email"),
                designation = o.optString("designation"), companyName = o.optString("companyName"),
                companyLocation = o.optString("companyLocation"), companyTrn = o.optString("companyTrn"),
                address = o.optString("address"),
            )
        }

        fun parseLpos(arr: JSONArray?): List<LocalPurchaseOrder> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                val customs = o.optJSONArray("customCharges")
                LocalPurchaseOrder(
                    id = requireId(o, "purchase order"),
                    number = o.optString("number"),
                    date = o.optString("date"),
                    status = LpoStatuses.normalize(o.optString("status")),
                    currency = o.optString("currency", "AED"),
                    supplierCompanyId = o.optString("supplierCompanyId"),
                    supplierName = o.optString("supplierName"),
                    supplierLocation = o.optString("supplierLocation"),
                    supplierTrn = o.optString("supplierTrn"),
                    supplierContact = o.optString("supplierContact"),
                    buyerName = o.optString("buyerName"),
                    buyerCompany = o.optString("buyerCompany"),
                    buyerPhone = o.optString("buyerPhone"),
                    buyerEmail = o.optString("buyerEmail"),
                    buyerTrn = o.optString("buyerTrn"),
                    piId = o.optString("piId"),
                    piNumber = o.optString("piNumber"),
                    inquiryNumber = o.optString("inquiryNumber"),
                    projectName = o.optString("projectName"),
                    projectDescription = o.optString("projectDescription"),
                    preparedBy = o.optString("preparedBy"),
                    discountPercent = o.optDouble("discountPercent", 0.0),
                    taxPercent = o.optDouble("taxPercent", 5.0),
                    notes = o.optString("notes"), terms = o.optString("terms"),
                    sections = parseSections(o.optJSONArray("sections")),
                    lines = parseLines(o.optJSONArray("lines")),
                    charges = parseCharges(o.optJSONArray("charges")),
                    customCharges = if (customs == null) emptyList() else (0 until customs.length()).map { j ->
                        val c = customs.optJSONObject(j) ?: JSONObject()
                        CustomCharge(c.optString("id").ifBlank { newId() }, c.optString("name"), c.optDouble("amount"), c.optString("note"))
                    },
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                )
            }
        }

        fun parseLines(arr: JSONArray?): List<GlassLine> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                GlassLine(
                    id = o.optString("id").ifBlank { newId() },
                    glassRef = o.optString("glassRef"),
                    w1 = o.optInt("w1"), h1 = o.optInt("h1"), w2 = o.optInt("w2"), h2 = o.optInt("h2"),
                    // DA-03: 0 is a legitimate stored value (cleared qty) and
                    // must round-trip as 0 — never resurrected to 1. Negatives
                    // (corruption only) sanitise to 0 at this load boundary.
                    qty = InputSafety.qtyOnLoad(o.optInt("qty", 1)),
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
                    id = requireId(o, "inquiry"),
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
                    companyId = o.optString("companyId"),
                    specs = parseSections(o.optJSONArray("specs")),
                    lines = parseLines(o.optJSONArray("lines")),
                )
            }
        }

        fun parseSections(arr: JSONArray?): List<SpecSection> {
            if (arr == null || arr.length() == 0) return listOf(SpecSection())
            fun legacyThickness(s: String, def: Int): Int =
                Regex("""(\d+)\s*mm""").find(s.lowercase())?.groupValues?.get(1)?.toIntOrNull()?.let {
                    if (it in proglass.model.GlassCatalog.THICKNESSES) it else it
                } ?: def
            fun legacyColor(s: String): String {
                val l = s.lowercase()
                return proglass.model.GlassCatalog.COLORS.firstOrNull { l.contains(it.lowercase()) } ?: "Clear"
            }
            fun legacyFinish(s: String): String = when {
                s.contains("FT") -> "FT"
                s.contains("HS") -> "HS"
                else -> ""
            }
            fun legacySpacerType(s: String): String {
                val l = s.lowercase()
                return when {
                    l.contains("warm") -> "Warm Edge"
                    l.contains("black") -> "Black"
                    l.contains("dps") -> "DPS"
                    else -> "Normal"
                }
            }
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                val gt = o.optString("glassType", GlassTypes.SGU)
                val legacyPane1 = o.optString("pane1Build", o.optString("thicknessLabel", "6mm Clear FT"))
                val legacyPane2 = o.optString("pane2Build", "6mm Clear FT")
                val legacySpacer = o.optString("spacer", "12mm ASP")
                SpecSection(
                    id = o.optString("id").ifBlank { newId() },
                    name = o.optString("name", "Spec ${i + 1}"),
                    specLabel = o.optString("specLabel"),
                    glassType = if (gt in GlassTypes.ALL) gt else GlassTypes.SGU,
                    pane1ThicknessMm = if (o.has("pane1ThicknessMm")) o.optInt("pane1ThicknessMm", 6) else legacyThickness(legacyPane1, 6),
                    pane1Color = o.optString("pane1Color").ifBlank { legacyColor(legacyPane1) },
                    pane1Finish = if (o.has("pane1Finish")) o.optString("pane1Finish") else legacyFinish(legacyPane1),
                    pane2ThicknessMm = if (o.has("pane2ThicknessMm")) o.optInt("pane2ThicknessMm", 6) else legacyThickness(legacyPane2, 6),
                    pane2Color = o.optString("pane2Color").ifBlank { legacyColor(legacyPane2) },
                    pane2Finish = if (o.has("pane2Finish")) o.optString("pane2Finish") else legacyFinish(legacyPane2),
                    spacerSizeMm = if (o.has("spacerSizeMm")) o.optInt("spacerSizeMm", 12) else legacyThickness(legacySpacer, 12),
                    spacerType = o.optString("spacerType").ifBlank { legacySpacerType(legacySpacer) },
                    interlayerType = o.optString("interlayerType").ifBlank { o.optString("interlayer", "PVB") },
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
                    id = requireId(o, "proforma invoice"),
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
                    companyId = o.optString("companyId"),
                    piType = PiTypes.normalize(o.optString("piType")),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                )
            }
        }

        fun parseStocks(arr: JSONArray?): List<StockSheet> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                StockSheet(
                    id = requireId(o, "stock sheet"),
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
