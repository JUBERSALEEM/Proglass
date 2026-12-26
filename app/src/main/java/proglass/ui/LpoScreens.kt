package proglass.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import proglass.core.AppStore
import proglass.core.LpoCalc
import proglass.core.Money
import proglass.core.todayStr
import proglass.model.LocalPurchaseOrder
import proglass.model.ValidationLimits
import proglass.model.LpoStatuses

/** Letterhead fallback chain: About company settings → My Profile company. */
fun letterheadOf(store: AppStore): Triple<String, String, String> {
    val p = store.userProfile
    return Triple(
        store.companyName.ifBlank { p.companyName },
        store.companyLocation.ifBlank { p.companyLocation.ifBlank { p.address } },
        store.companyTrn.ifBlank { p.companyTrn },
    )
}

// ── LPO list ────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LpoListScreen(store: AppStore, onBack: () -> Unit, onOpen: (String) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Local Purchase Orders") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp)) {
            Spacer(Modifier.height(6.dp))
            if (store.lpos.isEmpty()) {
                GlassCard {
                    Text(
                        "No LPOs yet. An LPO is created from a confirmed proforma invoice: open the proforma (its prices entered manually in Step 5) and tap “Create LPO from this Proforma”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(store.lpos.sortedByDescending { it.updatedAt }, key = { it.id }) { lpo ->
                    val totals = LpoCalc.totals(lpo)
                    GlassCard(Modifier.clickable { onOpen(lpo.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(lpo.number.ifBlank { "LPO" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOf(lpo.supplierName, lpo.projectName, lpo.status)
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                )
                            }
                            Text(
                                Money.fmt(totals.grandTotal, lpo.currency),
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

// ── LPO editor ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LpoEditorScreen(store: AppStore, lpoId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val original = remember(lpoId) { store.lpos.firstOrNull { it.id == lpoId } }
    var savedId by remember(lpoId) { mutableStateOf(original?.id) }
    var number by remember(lpoId) { mutableStateOf(original?.number ?: store.nextLpoNumber()) }
    var date by remember { mutableStateOf(original?.date ?: todayStr()) }
    var status by remember { mutableStateOf(original?.status ?: "Draft") }
    var supplierName by remember { mutableStateOf(original?.supplierName.orEmpty()) }
    var supplierContact by remember { mutableStateOf(original?.supplierContact.orEmpty()) }
    var supplierLocation by remember { mutableStateOf(original?.supplierLocation.orEmpty()) }
    var supplierTrn by remember { mutableStateOf(original?.supplierTrn.orEmpty()) }
    var buyerName by remember { mutableStateOf(original?.buyerName.orEmpty()) }
    var buyerCompany by remember { mutableStateOf(original?.buyerCompany.orEmpty()) }
    var buyerPhone by remember { mutableStateOf(original?.buyerPhone.orEmpty()) }
    var buyerEmail by remember { mutableStateOf(original?.buyerEmail.orEmpty()) }
    var buyerTrn by remember { mutableStateOf(original?.buyerTrn.orEmpty()) }
    var preparedBy by remember { mutableStateOf(original?.preparedBy.orEmpty()) }
    var currency by remember { mutableStateOf(original?.currency ?: store.currency) }
    var discountPercent by remember { mutableStateOf(original?.discountPercent ?: 0.0) }
    var taxPercent by remember { mutableStateOf(original?.taxPercent ?: store.defaultTaxPercent) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var termsText by remember { mutableStateOf(original?.terms.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    var savedPopup by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }

    fun snapshot(id: String = savedId ?: ""): LocalPurchaseOrder = LocalPurchaseOrder(
        id = id.ifBlank { original?.id.orEmpty() },
        number = number, date = date.ifBlank { todayStr() },
        status = LpoStatuses.normalize(status), currency = currency.ifBlank { "AED" },
        supplierCompanyId = original?.supplierCompanyId.orEmpty(),
        supplierName = supplierName, supplierContact = supplierContact,
        supplierLocation = supplierLocation, supplierTrn = supplierTrn,
        buyerName = buyerName, buyerCompany = buyerCompany, buyerPhone = buyerPhone,
        buyerEmail = buyerEmail, buyerTrn = buyerTrn,
        piId = original?.piId.orEmpty(), piNumber = original?.piNumber.orEmpty(),
        inquiryNumber = original?.inquiryNumber.orEmpty(),
        projectName = original?.projectName.orEmpty(),
        projectDescription = original?.projectDescription.orEmpty(),
        preparedBy = preparedBy,
        discountPercent = discountPercent, taxPercent = taxPercent,
        notes = notes, terms = termsText,
        sections = original?.sections.orEmpty(), lines = original?.lines.orEmpty(),
        charges = original?.charges ?: proglass.model.ChargeState.defaults(),
        customCharges = original?.customCharges.orEmpty(),
        createdAt = original?.createdAt ?: System.currentTimeMillis(),
    )

    fun doSave() {
        val draft = snapshot()
        val errors = ValidationLimits.validateLpo(draft, store.lpos.map { it.id to it.number })
        if (errors.isNotEmpty()) {
            message = errors.joinToString("\n")
            return
        }
        scope.launch {
            val saved = store.saveLpo(draft)
            // Gate success UI on the persist outcome: a failed save shows
            // the root save-error dialog instead of a false success.
            if (store.saveError == null) {
                savedId = saved.id
                number = saved.number
                message = "Saved ${saved.number}"
                savedPopup = "LPO ${saved.number} saved successfully."
            }
        }
    }

    val snap = snapshot()
    val totals = LpoCalc.totals(snap)
    val (lhName, lhLoc, lhTrn) = letterheadOf(store)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) "New LPO" else "LPO $number") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (savedId != null) {
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Filled.Delete, "Delete LPO", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Local Purchase Order raised from proforma ${original?.piNumber.orEmpty().ifBlank { "—" }}. " +
                    "Items and prices are the confirmed PI snapshot — edit supplier/buyer details, status and terms, then export the A4 PDF.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GlassCard {
                SectionTitle("LPO details")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("LPO No.", number, { number = it }, Modifier.weight(1f))
                    ProField("Date (yyyy-MM-dd)", date, { date = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Prepared by", preparedBy, { preparedBy = it }, Modifier.weight(1f))
                    CurrencyPicker("Currency", currency, Modifier.weight(1f)) { currency = it }
                }
                Spacer(Modifier.height(8.dp))
                Text("Status", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                ChipSelectRow(LpoStatuses.ALL, status) { status = it }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("Discount %", discountPercent, { discountPercent = it }, Modifier.weight(1f))
                    DoubleField("Tax %", taxPercent, { taxPercent = it }, Modifier.weight(1f))
                }
                if (original?.piNumber?.isNotBlank() == true) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Source proforma: ${original.piNumber}" +
                            (original.inquiryNumber.ifBlank { null }?.let { "  ·  Inquiry $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            GlassCard {
                SectionTitle("Supplier (glass company)")
                Spacer(Modifier.height(6.dp))
                ProField("Supplier company *", supplierName, { supplierName = it })
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Attention / contact", supplierContact, { supplierContact = it }, Modifier.weight(1f))
                    ProField("TRN / VAT", supplierTrn, { supplierTrn = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                ProField("Supplier location", supplierLocation, { supplierLocation = it })
            }
            GlassCard {
                SectionTitle("Buyer (us)")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Buyer name", buyerName, { buyerName = it }, Modifier.weight(1f))
                    ProField("Buyer company", buyerCompany, { buyerCompany = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Contact number", buyerPhone, { buyerPhone = it }, Modifier.weight(1f))
                    ProField("Email", buyerEmail, { buyerEmail = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                ProField("Buyer TRN / VAT", buyerTrn, { buyerTrn = it })
            }
            GlassCard {
                SectionTitle("Order items (from proforma)")
                Spacer(Modifier.height(4.dp))
                snap.sections.forEachIndexed { gi, sec ->
                    val groupLines = snap.lines.filter { it.isValid && it.groupIndex == gi }
                    val gVal = groupLines.sumOf { proglass.core.ManualPricing.lineValue(it) }
                    val gSqm = groupLines.sumOf { proglass.core.SqmCalc.total(it.w1, it.h1, it.qty) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(
                            "Specification ${gi + 1}: ${sec.displaySpecLabel.ifBlank { sec.name }}",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${groupLines.sumOf { it.qty }} pcs · ${proglass.core.SqmCalc.fmt3(gSqm)} SQM · ${Money.fmt(gVal, currency)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Glass ${Money.fmt(totals.glassValue, currency)} + Other charges ${Money.fmt(totals.otherCharges, currency)}" +
                        " − Discount ${Money.fmt(totals.discountAmount, currency)} + Tax ${Money.fmt(totals.taxAmount, currency)}" +
                        " = ${Money.fmt(totals.grandTotal, currency)}",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            GlassCard {
                SectionTitle("Terms & notes")
                Spacer(Modifier.height(6.dp))
                ProField("Terms & conditions (printed on LPO)", termsText, { termsText = it }, singleLine = false, minLines = 3)
                Spacer(Modifier.height(6.dp))
                ProField("Notes", notes, { notes = it }, singleLine = false, minLines = 2)
            }

            savedPopup?.let { msg ->
                SaveSuccessDialog(title = "LPO Saved", message = msg) { savedPopup = null }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            Button(onClick = { doSave() }, modifier = Modifier.fillMaxWidth()) { Text("Save LPO") }

            GlassCard {
                SectionTitle("A4 document preview")
                Text(
                    "Exactly as printed on the exported PDF: supplier and buyer blocks, specification tables, charges, totals, terms and acknowledgement signature.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LpoDocumentPreview(lpo = snap, companyName = lhName, companyLocation = lhLoc, companyTrn = lhTrn)
            }

            GlassCard {
                SectionTitle("Export LPO")
                Text(
                    "Excel: Items, Charges and Summary sheets. CSV: item grid. PDF: professional A4 Local Purchase Order.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val piSnap = LpoCalc.asPi(snap)
                ExportBar(
                    baseName = number.ifBlank { "LPO" },
                    xlsx = {
                        proglass.core.XlsxIo.write(
                            listOf(
                                proglass.core.XlsxIo.Sheet("Items", proglass.core.proformaLinesRows(piSnap)),
                                proglass.core.XlsxIo.Sheet("Charges", proglass.core.proformaChargesRows(piSnap)),
                                proglass.core.XlsxIo.Sheet("Summary", listOf(listOf("Item", "Amount (${snap.currency})")) + proglass.core.proformaSummaryRows(piSnap)),
                            ),
                        )
                    },
                    csv = { proglass.core.proformaLinesRows(piSnap) },
                    pdf = { proglass.core.lpoPdfBytes(snap, lhName, lhLoc, lhTrn) },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDelete) {
        ConfirmDialog(
            title = "Delete LPO?",
            message = "This permanently deletes LPO $number from this device. The source proforma is not affected.",
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                scope.launch {
                    savedId?.let { store.deleteLpo(it) }
                    onBack()
                }
            },
        )
    }
}

// ── On-screen A4 preview (mirrors the exported LPO PDF) ─────────────────────

@Composable
fun LpoDocumentPreview(lpo: LocalPurchaseOrder, companyName: String, companyLocation: String, companyTrn: String) {
    val cur = lpo.currency.ifBlank { "AED" }
    val totals = LpoCalc.totals(lpo)
    val metrics = LpoCalc.metrics(lpo)
    var grandQty = 0
    var grandSqm = 0.0
    var grandValue = 0.0

    Column(
        Modifier.fillMaxWidth().border(1.dp, DocBorder).background(Color.White).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(companyName.ifBlank { "ProGlass" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DocAccent)
                Text(
                    "Premium Glass Glazing, High-Yield Manufacturing & Logistics Spec",
                    style = MaterialTheme.typography.labelSmall, color = DocMuted,
                )
                Text(
                    if (companyLocation.isBlank()) "• www.proglass-automation.com" else "$companyLocation • www.proglass-automation.com",
                    style = MaterialTheme.typography.labelSmall, color = DocMuted,
                )
                Row {
                    Text("TRN:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = DocMuted)
                    Spacer(Modifier.width(4.dp))
                    Text(companyTrn.ifBlank { "—" }, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(
                Modifier.width(168.dp).border(1.dp, Color(0xFFB9C6D8)).background(DocSurface).padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Local Purchase Order", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                DocPaperBorder()
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("Ref No:", style = MaterialTheme.typography.labelSmall, color = DocMuted)
                    Spacer(Modifier.weight(1f))
                    Text(lpo.number.ifBlank { "—" }, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Date:", style = MaterialTheme.typography.labelSmall, color = DocMuted)
                    Spacer(Modifier.weight(1f))
                    Text(docFmtDate(lpo.date), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(DocAccent))

        DocInfoCard(
            "SUPPLIER",
            listOf(
                "COMPANY NAME" to lpo.supplierName,
                "LOCATION" to lpo.supplierLocation,
                "ATTENTION" to lpo.supplierContact,
                "TRN/VAT Number:" to lpo.supplierTrn,
            ),
        )
        DocInfoCard(
            "BUYER",
            listOf(
                "COMPANY NAME" to lpo.buyerCompany,
                "BUYER NAME" to lpo.buyerName,
                "CONTACT PHONE" to lpo.buyerPhone,
                "EMAIL" to lpo.buyerEmail,
                "TRN/VAT Number:" to lpo.buyerTrn,
            ),
        )
        DocPaperBorder()

        lpo.sections.forEachIndexed { gi, sec ->
            val groupLines = lpo.lines.filter { it.isValid && it.groupIndex == gi }
            val gQty = groupLines.sumOf { it.qty }
            val gSqm = groupLines.sumOf { proglass.core.SqmCalc.total(it.w1, it.h1, it.qty) }
            val gVal = groupLines.sumOf { proglass.core.ManualPricing.lineValue(it) }
            grandQty += gQty; grandSqm += gSqm; grandValue += gVal
            DocSectionBanner("Specification ${gi + 1}: ${sec.displaySpecLabel.ifBlank { sec.name }}")
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().background(DocAccent)) {
                    docCell("#", Modifier.width(22.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("GLASS REF", Modifier.weight(1.5f), bold = true, color = Color.White)
                    docCell("W1", Modifier.width(30.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("H1", Modifier.width(30.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("W2", Modifier.width(30.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("H2", Modifier.width(30.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("QTY", Modifier.width(32.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("SQM", Modifier.width(44.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("TOTAL SQM", Modifier.width(56.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("PRICE", Modifier.width(52.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("TOTAL", Modifier.width(58.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                }
                if (groupLines.isEmpty()) {
                    Text("No items in this specification.", Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall, color = DocMuted)
                }
                groupLines.forEachIndexed { i, l ->
                    Row(Modifier.fillMaxWidth().background(if (i % 2 == 1) DocSurface else Color.White)) {
                        docCell((i + 1).toString(), Modifier.width(22.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        docCell(l.glassRef.ifBlank { "—" }, Modifier.weight(1.5f))
                        docCell(l.w1.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.h1.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.w2.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.h2.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.qty.toString(), Modifier.width(32.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        docCell(proglass.core.num3(proglass.core.SqmCalc.panel(l.w1, l.h1)), Modifier.width(44.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(proglass.core.num3(proglass.core.SqmCalc.total(l.w1, l.h1, l.qty)), Modifier.width(56.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(proglass.core.num(l.price), Modifier.width(52.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(proglass.core.num(proglass.core.ManualPricing.lineValue(l)), Modifier.width(58.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    DocPaperBorder()
                }
                Row(Modifier.fillMaxWidth().background(DocSurface)) {
                    docCell("SPEC SUB-TOTAL", Modifier.weight(1f), bold = true, color = DocAccent)
                    docCell(gQty.toString(), Modifier.width(32.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("", Modifier.width(44.dp))
                    docCell(proglass.core.num3(proglass.core.SqmCalc.round3(gSqm)), Modifier.width(56.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("", Modifier.width(52.dp))
                    docCell(proglass.core.num(Money.round(gVal)), Modifier.width(58.dp), bold = true, color = DocSuccess, align = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            Spacer(Modifier.height(2.dp))
        }

        Row(
            Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "GRAND SPEC TOTAL  •  ${lpo.sections.size} Specs  •  QTY: $grandQty  •  TOTAL SQM: ${proglass.core.num3(proglass.core.SqmCalc.round3(grandSqm))}",
                Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 2,
            )
            Text("VALUE: $cur  ", color = Color(0xFFC5D0DE), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
            Text(proglass.core.num(Money.round(grandValue)), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        }

        val chargeTexts = mutableListOf<Triple<String, String, String>>()
        lpo.charges.filter { it.enabled }.forEach { c ->
            val tpl = proglass.model.ChargeTemplates.byKey(c.key)
            val qty = proglass.core.PiCalc.chargeQty(c, metrics)
            val qtyLabel = when {
                c.key == "DELIVERY" -> "1 TRIP"
                c.key == "WASTAGE" -> "${docFmtPct(c.rate)}%"
                else -> {
                    val q = if (qty == qty.toLong().toDouble()) qty.toLong().toString()
                    else proglass.core.num3(qty).trimEnd('0').trimEnd('.')
                    "$q ${tpl.unit.name}"
                }
            }
            val rateLabel = if (c.key == "WASTAGE") "—" else proglass.core.num(c.rate)
            chargeTexts += Triple(tpl.name, "$qtyLabel  ·  Rate: $rateLabel", proglass.core.num(proglass.core.PiCalc.chargeAmount(c, metrics)))
        }
        lpo.customCharges.forEach { c -> chargeTexts += Triple(c.name, "1  ·  Rate: ${proglass.core.num(c.amount)}", proglass.core.num(c.amount)) }
        if (chargeTexts.isNotEmpty()) {
            DocSectionBanner("SUPPLEMENTARY / FABRICATION OTHER CHARGES")
            Column(Modifier.fillMaxWidth().background(DocSurfaceAlt).border(1.dp, DocBorder).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                chargeTexts.forEach { (name, mid, amount) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(mid, style = MaterialTheme.typography.bodySmall, color = DocMuted, maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                        Text(amount, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
                DocPaperBorder()
                Row(Modifier.fillMaxWidth()) {
                    Text("OTHER CHARGES SUBTOTAL", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = DocAccent)
                    Text("${proglass.core.num(totals.otherCharges)} $cur", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = DocSuccess)
                }
            }
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Spacer(Modifier.height(2.dp))
            DocPaperBorder()
            Spacer(Modifier.height(4.dp))
            SummaryTextRow("Glass Materials Total:", "${proglass.core.num(totals.glassValue)} $cur")
            SummaryTextRow("Other Processing/Delivery Total:", "${proglass.core.num(totals.otherCharges)} $cur")
            DocPaperBorder()
            Spacer(Modifier.height(4.dp))
            SummaryTextRow("Estimated Net Subtotal:", "${proglass.core.num(totals.taxable)} $cur", bold = true)
            if (totals.discountAmount > 0) {
                SummaryTextRow("DISCOUNT", "- ${proglass.core.num(totals.discountAmount)} $cur", color = DocDanger)
            }
            if (lpo.taxPercent > 0) {
                SummaryTextRow("Standard VAT (${docFmtPct(lpo.taxPercent)}%):", "${proglass.core.num(totals.taxAmount)} $cur")
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(0.72f).background(DocAccent).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (lpo.taxPercent > 0) "TOTAL EST VALUE (VAT INC):" else "TOTAL EST VALUE:",
                    Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                )
                Text("${proglass.core.num(totals.grandTotal)} $cur", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
        }

        val refLine = listOfNotNull(
            lpo.piNumber.ifBlank { null }?.let { "Against proforma $it" },
            lpo.inquiryNumber.ifBlank { null }?.let { "Inquiry $it" },
            lpo.projectName.ifBlank { null },
        ).joinToString("  ·  ")
        if (refLine.isNotBlank()) {
            Text(refLine, style = MaterialTheme.typography.bodySmall, color = DocMuted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }

        DocSectionBanner("TERMS & CONDITIONS")
        Column(Modifier.fillMaxWidth().background(DocSurfaceAlt).border(1.dp, DocBorder).padding(8.dp)) {
            Text(
                lpo.terms.ifBlank { proglass.model.LPO_DEFAULT_TERMS },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (lpo.notes.isNotBlank()) {
            Text(lpo.notes, style = MaterialTheme.typography.bodySmall, color = DocMuted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).border(1.dp, DocBorder).background(Color.White).padding(8.dp)) {
                Text("PREPARED BY (ERP AUTHENTICATED)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 6.dp, vertical = 3.dp), maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Text(lpo.preparedBy.ifBlank { lpo.buyerName }.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                if (lpo.buyerCompany.isNotBlank()) {
                    Text(lpo.buyerCompany, style = MaterialTheme.typography.bodySmall, color = DocMuted)
                }
                Row {
                    Text("Status:", style = MaterialTheme.typography.bodySmall, color = DocMuted)
                    Spacer(Modifier.width(4.dp))
                    Text(lpo.status.ifBlank { "Draft" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = docStatusUiColor(lpo.status))
                }
            }
            Column(Modifier.weight(1f).border(1.dp, DocBorder).background(Color.White).padding(8.dp)) {
                Text("SUPPLIER ACKNOWLEDGEMENT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 6.dp, vertical = 3.dp), maxLines = 1)
                Spacer(Modifier.height(6.dp))
                SignRuledLine("Approval Sign:")
                Spacer(Modifier.height(8.dp))
                SignRuledLine("Mobile Number:")
                Spacer(Modifier.height(4.dp))
                Text("Company Stamp & Signature", style = MaterialTheme.typography.labelSmall, color = DocMuted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            }
        }

        DocPaperBorder()
        Row(Modifier.fillMaxWidth()) {
            Text(
                listOfNotNull(lpo.number.ifBlank { null }, "Printed ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.US).format(java.util.Date())}").joinToString("  ·  "),
                Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = DocMuted, maxLines = 1,
            )
            Text("Page 1", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = DocMuted)
        }
    }
}
