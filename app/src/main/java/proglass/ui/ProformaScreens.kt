package proglass.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import proglass.core.AppStore
import proglass.core.LineCalc
import proglass.core.LineImport
import proglass.core.Money
import proglass.core.PiCalc
import proglass.core.ManualPricing
import proglass.core.num
import proglass.core.num3
import proglass.core.SqmCalc
import proglass.core.XlsxIo
import proglass.core.proformaChargesRows
import proglass.core.proformaLinesRows
import proglass.core.proformaPdfBytes
import proglass.core.proformaSummaryRows
import proglass.core.todayStr
import proglass.model.ChargeState
import proglass.model.ChargeTemplates
import proglass.model.ChargeUnit
import proglass.model.CustomCharge
import proglass.model.GlassLine
import proglass.model.GlassTypes
import proglass.model.PiStatuses
import proglass.model.PiTypes
import proglass.model.Company
import proglass.model.SpecSection
import proglass.model.ProformaInvoice
import proglass.model.ValidationLimits
import proglass.model.newId
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProformaListScreen(
    store: AppStore,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    val filtered = store.proformas.filter { pi ->
        (statusFilter == "All" || pi.status == statusFilter) &&
            (query.isBlank() || pi.customerName.contains(query, true) || pi.projectName.contains(query, true) || pi.number.contains(query, true))
    }.sortedByDescending { it.updatedAt }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Proforma Invoices") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = onNew) { Icon(Icons.Filled.Add, "New proforma") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text("Search customer, project, number…") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            ChipSelectRow(listOf("All") + PiStatuses.ALL, statusFilter) { statusFilter = it }
            Spacer(Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Text(
                    if (store.proformas.isEmpty()) "No proforma invoices yet. Tap + to create one."
                    else "No proformas match your search/filter.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.id }) { pi ->
                    val totals = PiCalc.totals(pi)
                    GlassCard(Modifier.clickable { onOpen(pi.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pi.number, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(pi.customerName.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium)
                                Text(pi.projectName.ifBlank { "Project not set" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusChip(pi.status)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${SqmCalc.fmt3(totals.metrics.totalSqm1)} SQM · ${totals.metrics.totalPieces} pcs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Money.fmt(totals.grandTotal, pi.currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        if (pi.inquiryNumber.isNotBlank()) {
                            Text("From inquiry ${pi.inquiryNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onOpen(pi.id) }) { Text("Open") }
                            TextButton(onClick = { scope.launch { store.duplicateProforma(pi) } }) { Text("Duplicate") }
                            TextButton(onClick = { scope.launch { store.deleteProforma(pi.id) } }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(70.dp)) }
            }
        }
    }
}

/** Wizard tabs for the proforma editor — the reference Steps 4, 5 and 6 plus a summary. */
private val WIZARD_STEPS = listOf("1 Specs · Step 4", "2 Items · Step 5", "3 Charges · Step 6", "4 Summary")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProformaEditorScreen(
    store: AppStore,
    proformaId: String?,
    onBack: () -> Unit,
    onOpenOptimizer: () -> Unit,
    onOpenLpo: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val original = remember(proformaId) { store.proformas.firstOrNull { it.id == proformaId } }
    var savedId by remember(proformaId) { mutableStateOf(original?.id) }
    var number by remember(proformaId) { mutableStateOf(original?.number ?: store.nextProformaNumber()) }
    var customer by remember { mutableStateOf(original?.customerName.orEmpty()) }
    var location by remember { mutableStateOf(original?.customerLocation.orEmpty()) }
    var project by remember { mutableStateOf(original?.projectName.orEmpty()) }
    var description by remember { mutableStateOf(original?.projectDescription.orEmpty()) }
    var salesman by remember { mutableStateOf(original?.salesmanName.orEmpty()) }
    var date by remember { mutableStateOf(original?.date ?: todayStr()) }
    var validityDays by remember { mutableStateOf(original?.validityDays ?: 30) }
    var status by remember { mutableStateOf(original?.status ?: "Draft") }
    var currency by remember { mutableStateOf(original?.currency ?: store.currency) }
    var companyId by remember { mutableStateOf(original?.companyId.orEmpty()) }
    var piType by remember { mutableStateOf(PiTypes.normalize(original?.piType)) }
    var discountPercent by remember { mutableStateOf(original?.discountPercent ?: 0.0) }
    var taxPercent by remember { mutableStateOf(original?.taxPercent ?: store.defaultTaxPercent) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var termsText by remember { mutableStateOf(original?.terms.orEmpty()) }
    var step by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val sections = remember(proformaId) {
        mutableStateListOf<SpecSection>().apply {
            addAll(original?.sections?.takeIf { it.isNotEmpty() } ?: listOf(SpecSection()))
        }
    }
    val lines = remember(proformaId) {
        mutableStateListOf<GlassLine>().apply {
            val src = original?.lines.orEmpty()
            if (src.isEmpty()) add(GlassLine()) else addAll(src)
        }
    }
    val charges = remember(proformaId) {
        mutableStateListOf<ChargeState>().apply { addAll(original?.charges ?: ChargeState.defaults()) }
    }
    val customs = remember(proformaId) {
        mutableStateListOf<CustomCharge>().apply { addAll(original?.customCharges.orEmpty()) }
    }

    fun snapshot(spId: String = savedId ?: ""): ProformaInvoice = ProformaInvoice(
        id = spId, number = number,
        customerName = customer, customerLocation = location,
        projectName = project, projectDescription = description, salesmanName = salesman,
        date = date.ifBlank { todayStr() }, validityDays = validityDays,
        status = PiStatuses.normalize(status), currency = currency.ifBlank { "AED" },
        notes = notes, terms = termsText,
        discountPercent = discountPercent, taxPercent = taxPercent,
        sections = sections.toList(), lines = lines.toList(),
        charges = charges.toList(), customCharges = customs.toList(),
        inquiryId = original?.inquiryId.orEmpty(), inquiryNumber = original?.inquiryNumber.orEmpty(),
        companyId = companyId, piType = piType,
    )

    fun doSave() {
        val draft = snapshot()
        val errors = ValidationLimits.validateProforma(draft)
        if (errors.isNotEmpty()) {
            message = errors.joinToString("\n")
            step = 3
            return
        }
        scope.launch {
            val saved = store.saveProforma(draft)
            savedId = saved.id
            number = saved.number
            message = "Saved ${saved.number}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) "New Proforma" else "Proforma $number") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (savedId != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, "Delete proforma", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(10.dp))
            // Wizard stepper (Step 4 → 5 → 6 → Summary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                WIZARD_STEPS.forEachIndexed { i, label ->
                    val selected = step == i
                    OutlinedButton(
                        onClick = { step = i },
                        modifier = Modifier.weight(1f).height(38.dp),
                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent,
                        ),
                    ) { Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                }
            }
            Spacer(Modifier.height(10.dp))

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (step) {
                    0 -> Step4SpecGenerator(
                        sections = sections,
                        onChange = { idx, sec -> sections[idx] = sec },
                        onAdd = {
                            sections.add(SpecSection(name = "Spec ${sections.size + 1}"))
                        },
                        onRemove = { idx ->
                            if (sections.size > 1) {
                                sections.removeAt(idx)
                                // drop lines of the removed group; shift higher groups down
                                val kept = lines.mapNotNull { l ->
                                    when {
                                        l.groupIndex == idx -> null
                                        l.groupIndex > idx -> l.copy(groupIndex = l.groupIndex - 1)
                                        else -> l
                                    }
                                }
                                lines.clear(); lines.addAll(if (kept.isEmpty()) listOf(GlassLine()) else kept)
                            }
                        },
                    )
                    1 -> Step5Items(
                        snapshot = snapshot(),
                        sections = sections.toList(),
                        lines = lines,
                        currency = currency,
                        onLineChange = { idx, updated -> lines[idx] = updated },
                        onAddLine = { groupIdx -> lines.add(GlassLine(groupIndex = groupIdx, sort = lines.size)) },
                        onDeleteLine = { idx -> lines.removeAt(idx) },
                        onImportLines = { groupIdx, imported ->
                            lines.addAll(imported.map { it.copy(groupIndex = groupIdx, sort = lines.size) })
                        },
                        onMessage = { message = it },
                        onOpenOptimizer = onOpenOptimizer,
                    )
                    2 -> Step6Charges(
                        charges = charges,
                        customs = customs,
                        metrics = PiCalc.metrics(snapshot()),
                        currency = currency,
                        onChargeChange = { idx, c -> charges[idx] = c },
                        onCustomChange = { idx, c -> customs[idx] = c },
                        onAddCustom = { customs.add(CustomCharge()) },
                        onDeleteCustom = { idx -> customs.removeAt(idx) },
                        sections = sections.toList(),
                        onSuggest = {
                            charges.forEachIndexed { i, c ->
                                val anyDgu = sections.any { it.glassType == GlassTypes.DGU || it.glassType == GlassTypes.DGU_LAM }
                                val anyLam = sections.any { it.glassType == GlassTypes.LAM || it.glassType == GlassTypes.DGU_LAM }
                                val enable = when (c.key) {
                                    "ARGON_GAS" -> anyDgu
                                    "SILICON_BED" -> anyDgu
                                    "POLISH" -> lines.any { it.isValid }
                                    "POLISH_MATCHED_LAM" -> anyLam || anyDgu
                                    else -> c.enabled
                                }
                                charges[i] = c.copy(enabled = enable)
                            }
                            message = "Advanced suggestions applied (toggles only — rates stay yours to edit)."
                        },
                    )
                    else -> StepSummary(
                        number = number, onNumber = { number = it },
                        customer = customer, onCustomer = { customer = it },
                        location = location, onLocation = { location = it },
                        project = project, onProject = { project = it },
                        description = description, onDescription = { description = it },
                        salesman = salesman, onSalesman = { salesman = it },
                        date = date, onDate = { date = it },
                        validityDays = validityDays, onValidity = { validityDays = it },
                        status = status, onStatus = { status = it },
                        currency = currency, onCurrency = { currency = it },
                        discountPercent = discountPercent, onDiscount = { discountPercent = it },
                        taxPercent = taxPercent, onTax = { taxPercent = it },
                        notes = notes, onNotes = { notes = it },
                        terms = termsText, onTerms = { termsText = it },
                        pi = snapshot(),
                        errors = ValidationLimits.validateProforma(snapshot()),
                        companyName = store.companyName,
                        companyLocation = store.companyLocation,
                        companyTrn = store.companyTrn,
                        companies = store.companies,
                        companyId = companyId,
                        onCompany = { company ->
                            companyId = company?.id.orEmpty()
                            if (company != null) {
                                customer = company.name
                                location = company.location
                            }
                        },
                        piType = piType, onPiType = { piType = it },
                        onCreateLpo = {
                            val draft = snapshot()
                            val errs = ValidationLimits.validateProforma(draft)
                            if (errs.isNotEmpty()) {
                                message = errs.joinToString("\n")
                                step = 3
                            } else {
                                scope.launch {
                                    val saved = store.saveProforma(draft)
                                    savedId = saved.id
                                    number = saved.number
                                    val lpo = store.createLpoFromPi(saved)
                                    onOpenLpo(lpo.id)
                                }
                            }
                        },
                        onSave = { doSave() },
                    )
                }

                message?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (step > 0) {
                        OutlinedButton(onClick = { step-- }, Modifier.weight(1f)) { Text("Back") }
                    }
                    Button(onClick = { doSave() }, Modifier.weight(1f)) { Text("Save Proforma") }
                    if (step < 3) {
                        Button(onClick = { step++ }, Modifier.weight(1f)) { Text("Next") }
                    }
                }

                // Export is always available (uses the current unsaved state too).
                GlassCard {
                    SectionTitle("Export proforma invoice")
                    Text(
                        "Excel: Items, Charges and Summary sheets (single-row grid with manual Price). CSV: item grid. PDF: professional A4 proforma invoice.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    val snap = snapshot()
                    ExportBar(
                        baseName = number.ifBlank { "Proforma" },
                        xlsx = {
                            XlsxIo.write(
                                listOf(
                                    XlsxIo.Sheet("Items", proformaLinesRows(snap)),
                                    XlsxIo.Sheet("Charges", proformaChargesRows(snap)),
                                    XlsxIo.Sheet("Summary", listOf(listOf("Item", "Amount (${snap.currency})")) + proformaSummaryRows(snap)),
                                )
                            )
                        },
                        csv = { proformaLinesRows(snap) },
                        pdf = { val (n, l, tr) = letterheadOf(store); proformaPdfBytes(snap, n, l, tr) },
                    )
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = "Delete proforma?",
            message = "This permanently deletes proforma $number from this device.",
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    savedId?.let { store.deleteProforma(it) }
                    onBack()
                }
            },
        )
    }
}

// ── Step 4: Spec generator (no price calculation) ───────────────────────────

@Composable
private fun Step4SpecGenerator(
    sections: List<SpecSection>,
    onChange: (Int, SpecSection) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
) {
    Text(
        "Step 4 — Spec generator. Choose the glass build for each spec group; the generated specification label is what prints on the A4 document. " +
            "There is no price calculation here — enter the Price per SQM by hand on each row in Step 5.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    sections.forEachIndexed { idx, sec ->
        SpecGeneratorCard(
            index = idx, sec = sec,
            onChange = { onChange(idx, it) },
            onRemove = { onRemove(idx) },
            canRemove = sections.size > 1,
        )
    }
    AddLineButton("Add spec group") { onAdd() }
}

@Composable
private fun SpecGeneratorCard(
    index: Int,
    sec: SpecSection,
    onChange: (SpecSection) -> Unit,
    onRemove: () -> Unit,
    canRemove: Boolean,
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var nameText by remember(sec.id) { mutableStateOf(sec.name) }
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it; onChange(sec.copy(name = it)) },
                label = { Text("Group name") }, modifier = Modifier.weight(1f), singleLine = true,
            )
            if (canRemove) {
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, "Remove group", tint = MaterialTheme.colorScheme.error) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Glass type", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        ChipSelectRow(GlassTypes.ALL, sec.glassType) { onChange(sec.copy(glassType = it)) }
        Spacer(Modifier.height(8.dp))

        // Pane-build fields per glass type (builds only — no costs).
        when (sec.glassType) {
            GlassTypes.SGU -> {
                ProField("Pane build (e.g. 6mm Clear FT)", sec.pane1Build, { onChange(sec.copy(pane1Build = it)) })
            }
            GlassTypes.DGU -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Outer pane (e.g. 6mm Clear FT)", sec.pane1Build, { onChange(sec.copy(pane1Build = it)) }, Modifier.weight(1f))
                    ProField("Inner pane (e.g. 6mm Bronze FT)", sec.pane2Build, { onChange(sec.copy(pane2Build = it)) }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                ProField("Spacer / air gap (e.g. 12mm ASP)", sec.spacer, { onChange(sec.copy(spacer = it)) })
            }
            GlassTypes.LAM -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Outer pane (e.g. 6mm Clear FT)", sec.pane1Build, { onChange(sec.copy(pane1Build = it)) }, Modifier.weight(1f))
                    ProField("Inner pane (e.g. 6mm Clear FT)", sec.pane2Build, { onChange(sec.copy(pane2Build = it)) }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                ProField("Interlayer (e.g. PVB)", sec.interlayer, { onChange(sec.copy(interlayer = it)) })
            }
            else -> { // DGU+LAM
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Outer pane (e.g. 6mm Clear FT)", sec.pane1Build, { onChange(sec.copy(pane1Build = it)) }, Modifier.weight(1f))
                    ProField("Laminated panes (e.g. 6mm Clear FT)", sec.pane2Build, { onChange(sec.copy(pane2Build = it)) }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Spacer / air gap (e.g. 12mm ASP)", sec.spacer, { onChange(sec.copy(spacer = it)) }, Modifier.weight(1f))
                    ProField("Interlayer (e.g. PVB)", sec.interlayer, { onChange(sec.copy(interlayer = it)) }, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        ProField(
            "Spec label override (optional — blank = generated from builds)",
            sec.specLabel, { onChange(sec.copy(specLabel = it)) },
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Generated specification:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(
                sec.displaySpecLabel.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(8.dp))
        IntField(
            "Perimeter factor (LM — Step 6 linear-metre charges)",
            sec.perimeterFactor, { onChange(sec.copy(perimeterFactor = it.coerceAtLeast(1))) },
        )
    }
}

// ── Step 5: Item grid (single-row lines with manual Price) ──────────────────

@Composable
private fun Step5Items(
    snapshot: ProformaInvoice,
    sections: List<SpecSection>,
    lines: MutableList<GlassLine>,
    currency: String,
    onLineChange: (Int, GlassLine) -> Unit,
    onAddLine: (Int) -> Unit,
    onDeleteLine: (Int) -> Unit,
    onImportLines: (Int, List<GlassLine>) -> Unit,
    onMessage: (String) -> Unit,
    onOpenOptimizer: () -> Unit,
) {
    Text(
        "Step 5 — Glass sizes. One row per line: Glass Ref, W1, H1, W2, H2, Qty, SQM and Total SQM are calculated automatically; " +
            "enter the Price per SQM by hand — Total Price = Total SQM × Price.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onOpenOptimizer, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.ContentCut, contentDescription = null)
        Text("  Open Cutting Optimization for these sizes")
    }
    sections.forEachIndexed { groupIdx, sec ->
        val groupLineIndexes = lines.mapIndexed { i, l -> i to l }.filter { it.second.groupIndex == groupIdx }
        val groupValue = groupLineIndexes.sumOf { ManualPricing.lineValue(it.second) }
        val groupSqm = groupLineIndexes.sumOf {
            LineCalc.metrics(it.second, sec.perimeterFactor).totalSqm
        }
        val groupQty = groupLineIndexes.sumOf { it.second.qty }
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Specification ${groupIdx + 1}: ${sec.displaySpecLabel.ifBlank { sec.name }}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${sec.name} · ${sec.glassType} · $groupQty pcs · ${SqmCalc.fmt3(groupSqm)} SQM",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(Money.fmt(groupValue, currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            ImportButton(
                label = "Import Excel/CSV sizes into ${sec.name}",
                onRows = { rows, kind ->
                    val res = LineImport.fromRows(rows, groupIdx)
                    if (res.lines.isEmpty()) onMessage("No valid rows in that $kind file.")
                    else {
                        onImportLines(groupIdx, res.lines)
                        onMessage("Imported ${res.imported} rows (${res.skipped} skipped). SQM calculated automatically — enter Price per row.")
                    }
                },
                onMessage = onMessage,
            )
        }
        groupLineIndexes.forEach { (lineIdx, line) ->
            LineItemEditor(
                line = line, showPrice = true, currency = currency,
                onChange = { onLineChange(lineIdx, it) },
                onDelete = { onDeleteLine(lineIdx) },
            )
        }
        AddLineButton("Add line to ${sec.name}") { onAddLine(groupIdx) }
    }
    val totals = PiCalc.totals(snapshot)
    GlassCard {
        SectionTitle("Step 5 grand totals")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total SQM (pane 1)"); Text(SqmCalc.fmt3(totals.metrics.totalSqm1), fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total SQM (pane 2)"); Text(SqmCalc.fmt3(totals.metrics.totalSqm2))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Linear metres (both panes)"); Text(SqmCalc.fmt3(totals.metrics.totalLmBoth))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Glass value", fontWeight = FontWeight.SemiBold)
            Text(Money.fmt(totals.glassValue, currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

// ── Step 6: Other charges ───────────────────────────────────────────────────

@Composable
private fun Step6Charges(
    charges: MutableList<ChargeState>,
    customs: MutableList<CustomCharge>,
    metrics: proglass.core.PiMetrics,
    currency: String,
    sections: List<SpecSection>,
    onChargeChange: (Int, ChargeState) -> Unit,
    onCustomChange: (Int, CustomCharge) -> Unit,
    onAddCustom: () -> Unit,
    onDeleteCustom: (Int) -> Unit,
    onSuggest: () -> Unit,
) {
    Text(
        "Step 6 — Other charges & wastage (ported from the desktop reference). " +
            "Quantities are driven live by the Step 5 metrics (SQM / LM / pieces) unless you type an override. " +
            "Wastage is charged as a % of glass value.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSuggest, Modifier.weight(1f)) { Text("Advanced auto-suggest") }
    }
    charges.toList().forEachIndexed { idx, charge ->
        val tpl = ChargeTemplates.byKey(charge.key)
        val qty = PiCalc.chargeQty(charge, metrics)
        val amount = PiCalc.chargeAmount(charge, metrics)
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tpl.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ToggleRowPlain(charge.enabled) { onChargeChange(idx, charge.copy(enabled = it)) }
            }
            if (charge.enabled) {
                Spacer(Modifier.height(8.dp))
                // Metric source chips relevant to the unit.
                val sources = when (tpl.unit) {
                    ChargeUnit.SQM -> listOf("SQM1", "SQM_BOTH")
                    ChargeUnit.LM -> listOf("LM1", "LM_BOTH")
                    ChargeUnit.QTY -> listOf("PIECES")
                    ChargeUnit.FLAT -> listOf("FLAT")
                    ChargeUnit.PERCENT_GLASS -> listOf("PERCENT")
                }
                Text("Metric source", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                ChipSelectRow(sources, charge.sourceKey) { onChargeChange(idx, charge.copy(sourceKey = it)) }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField(
                        if (tpl.unit == ChargeUnit.PERCENT_GLASS) "Rate % " else "Rate",
                        charge.rate, { onChargeChange(idx, charge.copy(rate = it)) }, Modifier.weight(1f),
                    )
                    DoubleField(
                        "Qty override (0 = auto)",
                        charge.qtyOverride ?: 0.0,
                        { v -> onChargeChange(idx, charge.copy(qtyOverride = if (v > 0) v else null)) },
                        Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Qty ${SqmCalc.fmt3(qty)} × ${Money.fmtRate(charge.rate)}${if (tpl.unit == ChargeUnit.PERCENT_GLASS) "%" else ""}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(Money.fmt(amount, currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    SectionTitle("Custom charges")
    customs.toList().forEachIndexed { idx, c ->
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                var name by remember(c.id) { mutableStateOf(c.name) }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; onCustomChange(idx, c.copy(name = it)) },
                    label = { Text("Charge name") }, modifier = Modifier.weight(1f), singleLine = true,
                )
                IconButton(onClick = { onDeleteCustom(idx) }) {
                    Icon(Icons.Filled.Delete, "Delete custom charge", tint = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DoubleField("Amount ($currency)", c.amount, { onCustomChange(idx, c.copy(amount = it)) }, Modifier.weight(1f))
                ProField("Note", c.note, { onCustomChange(idx, c.copy(note = it)) }, Modifier.weight(1f))
            }
        }
    }
    AddLineButton("Add custom charge") { onAddCustom() }

    val otherTotal = charges.sumOf { PiCalc.chargeAmount(it, metrics) } + customs.sumOf { Money.round(it.amount) }
    GlassCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total other charges (Step 6)", fontWeight = FontWeight.Bold)
            Text(Money.fmt(otherTotal, currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            "Glass value ${Money.fmt(metrics.glassValue, currency)} · ${SqmCalc.fmt3(metrics.totalSqmBoth)} SQM · ${metrics.totalPieces} pcs",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRowPlain(checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
}

@Composable
private fun SummaryMoneyRow(label: String, value: Double, currency: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(Money.fmt(value, currency), fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

// ── Summary & invoice details ───────────────────────────────────────────────

@Composable
private fun StepSummary(
    number: String, onNumber: (String) -> Unit,
    customer: String, onCustomer: (String) -> Unit,
    location: String, onLocation: (String) -> Unit,
    project: String, onProject: (String) -> Unit,
    description: String, onDescription: (String) -> Unit,
    salesman: String, onSalesman: (String) -> Unit,
    date: String, onDate: (String) -> Unit,
    validityDays: Int, onValidity: (Int) -> Unit,
    status: String, onStatus: (String) -> Unit,
    currency: String, onCurrency: (String) -> Unit,
    discountPercent: Double, onDiscount: (Double) -> Unit,
    taxPercent: Double, onTax: (Double) -> Unit,
    notes: String, onNotes: (String) -> Unit,
    terms: String, onTerms: (String) -> Unit,
    pi: ProformaInvoice,
    errors: List<String>,
    companyName: String = "",
    companyLocation: String = "",
    companyTrn: String = "",
    companies: List<Company> = emptyList(),
    companyId: String = "",
    onCompany: (Company?) -> Unit = {},
    piType: String = PiTypes.ISSUED,
    onPiType: (String) -> Unit = {},
    onCreateLpo: () -> Unit = {},
    onSave: () -> Unit,
) {
    val totals = PiCalc.totals(pi)
    GlassCard {
        SectionTitle("Invoice details")
        Spacer(Modifier.height(8.dp))
        ProField("Proforma No.", number, onNumber)
        Spacer(Modifier.height(8.dp))
        ProField("Customer *", customer, onCustomer)
        Spacer(Modifier.height(6.dp))
        CompanyPickerRow(companies, companyId, onCompany)
        Spacer(Modifier.height(8.dp))
        ProField("Customer location", location, onLocation)
        Spacer(Modifier.height(8.dp))
        ProField("Project *", project, onProject)
        Spacer(Modifier.height(8.dp))
        ProField("Project description", description, onDescription, singleLine = false, minLines = 2)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProField("Salesman", salesman, onSalesman, Modifier.weight(1f))
            ProField("Currency (AED/INR/USD…)", currency, { onCurrency(it.uppercase().take(4)) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProField("Date (yyyy-MM-dd)", date, onDate, Modifier.weight(1f))
            IntField("Validity (days)", validityDays, { onValidity(it.coerceIn(0, 3650)) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Text("Status", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        ChipSelectRow(PiStatuses.ALL, status) { onStatus(it) }
        Spacer(Modifier.height(8.dp))
        Text("Proforma type", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        ChipSelectRow(PiTypes.ALL, piType) { onPiType(it) }
        Text(
            if (piType == PiTypes.RECEIVED)
                "Received: the glass company's PI recorded against our inquiry (enter their prices in Step 5). Convert to an LPO once confirmed."
            else
                "Issued: proforma issued by us to a customer.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DoubleField("Discount %", discountPercent, onDiscount, Modifier.weight(1f))
            DoubleField("Tax %", taxPercent, onTax, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        ProField("Notes", notes, onNotes, singleLine = false, minLines = 2)
        Spacer(Modifier.height(8.dp))
        ProField("Terms & conditions (printed on PDF)", terms, onTerms, singleLine = false, minLines = 3)
        if (pi.inquiryNumber.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Linked inquiry: ${pi.inquiryNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }

    GlassCard {
        SectionTitle("Local Purchase Order (LPO)")
        Text(
            "Order confirmed? Convert this proforma into an LPO — a priced purchase order snapshot of Step 5 items and Step 6 charges, ready to send to the supplier with its own A4 PDF.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onCreateLpo, modifier = Modifier.fillMaxWidth()) { Text("Create LPO from this Proforma") }
    }

    GlassCard {
        SectionTitle("A4 document preview")
        Text(
            "This professional A4 page is exactly what the PDF export prints: letterhead, client/project cards, specification tables, charges, totals, terms and signature lines.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        ProformaDocumentPreview(
            pi = pi,
            companyName = companyName,
            companyLocation = companyLocation,
            companyTrn = companyTrn,
        )
    }

    if (errors.isNotEmpty()) {
        GlassCard {
            Text("Before saving, please fix:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            errors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
    }

    GlassCard {
        SectionTitle("Summary")
        Spacer(Modifier.height(6.dp))
        SummaryMoneyRow("Glass value (Step 5)", totals.glassValue, currency)
        SummaryMoneyRow("Other charges (Step 6)", totals.otherCharges, currency)
        SummaryMoneyRow("Subtotal", totals.subtotal, currency)
        if (discountPercent > 0) SummaryMoneyRow("Discount (${discountPercent}%)", -totals.discountAmount, currency)
        SummaryMoneyRow("Taxable amount", totals.taxable, currency)
        SummaryMoneyRow("Tax (${currency} ${taxPercent}%)", totals.taxAmount, currency)
        Spacer(Modifier.height(6.dp))
        SummaryMoneyRow("GRAND TOTAL", totals.grandTotal, currency, bold = true)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Save Proforma Invoice") }
    }
}

// ── On-screen A4 paper preview (mirrors the exported PDF layout) ────────────
// Reference default theme tokens, shared by the Compose paper and the PDF:
// accent #0B1F3A, surface #F4F6F8, border #E5E7EB, muted #6B7280.

val DocAccent = Color(0xFF0B1F3A)
val DocSurface = Color(0xFFF4F6F8)
val DocSurfaceAlt = Color(0xFFEEF2F8)
val DocBorder = Color(0xFFE5E7EB)
val DocMuted = Color(0xFF6B7280)
val DocSuccess = Color(0xFF047857)
val DocDanger = Color(0xFFB91C1C)
val DocWarning = Color(0xFF9A6B00)

@Composable
fun DocPaperBorder() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(DocBorder))
}

@Composable
fun DocSectionBanner(title: String) {
    Box(
        Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 2)
    }
}

@Composable
fun DocInfoCard(title: String, rows: List<Pair<String, String>>) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, DocBorder).background(Color.White),
    ) {
        Box(Modifier.fillMaxWidth().padding(6.dp).background(DocAccent).padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        label, Modifier.width(118.dp),
                        style = MaterialTheme.typography.labelSmall, color = DocMuted, maxLines = 2,
                    )
                    Text(
                        value.ifBlank { "—" }, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 3,
                    )
                }
            }
        }
    }
}

fun docFmtDate(iso: String): String =
    try {
        java.time.LocalDate.parse(iso.trim())
            .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.US))
    } catch (e: Exception) {
        if (iso.isBlank()) "—" else iso
    }

fun docStatusUiColor(status: String): Color = when (status.trim().lowercase()) {
    "approved", "confirmed" -> DocSuccess
    "sent" -> DocAccent
    "rejected" -> DocDanger
    "expired" -> DocWarning
    else -> DocMuted
}

fun docFmtPct(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(java.util.Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

@Composable
fun docCell(
    text: String,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    color: Color = Color.Unspecified,
    align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
) {
    Text(
        text, modifier = modifier.padding(horizontal = 3.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
        textAlign = align, maxLines = 2,
    )
}

/**
 * Professional A4-style proforma preview — the same layout as the exported
 * PDF (letterhead + reference box → client/project cards → spec tables →
 * grand band → charges panel → financial waterfall → terms → signatures).
 * [companyName]/[companyLocation]/[companyTrn] come from Settings.
 */
@Composable
fun ProformaDocumentPreview(
    pi: ProformaInvoice,
    companyName: String,
    companyLocation: String,
    companyTrn: String,
) {
    val cur = pi.currency.ifBlank { "AED" }
    val metrics = PiCalc.metrics(pi)
    val totals = PiCalc.totals(pi)
    var grandQty = 0
    var grandSqm = 0.0
    var grandValue = 0.0

    Column(
        Modifier.fillMaxWidth().border(1.dp, DocBorder).background(Color.White).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Letterhead row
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
                Text("Proforma Invoice", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
                DocPaperBorder()
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("Ref No:", style = MaterialTheme.typography.labelSmall, color = DocMuted)
                    Spacer(Modifier.weight(1f))
                    Text(pi.number.ifBlank { "—" }, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Date:", style = MaterialTheme.typography.labelSmall, color = DocMuted)
                    Spacer(Modifier.weight(1f))
                    Text(docFmtDate(pi.date), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(DocAccent))

        // Client / project metric cards
        DocInfoCard(
            "CLIENT / BILL TO",
            listOf(
                "CUSTOMER NAME" to pi.customerName,
                "TRN/VAT Number:" to "",
                "ATTENTION NAME" to "",
                "CONTACT PHONE" to "",
                "BILLING ADDRESS" to pi.customerLocation,
                "CLIENT REFERENCE" to pi.inquiryNumber,
            ),
        )
        DocInfoCard(
            "PROJECT ESTIMATE METRIC",
            listOf(
                "PROJECT NAME" to pi.projectName,
                "PROJECT DESCRIPTION" to pi.projectDescription,
                "PROJECT REFERENCE" to pi.inquiryNumber,
                "SITE DELIVERY" to pi.customerLocation,
                "ASSIGNED SALESMAN" to pi.salesmanName,
                "VALID UNTIL" to "${try { java.time.LocalDate.parse(pi.date).plusDays(pi.validityDays.toLong()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.US)) } catch (e: Exception) { docFmtDate(pi.date) }} • ${pi.status}",
            ),
        )
        DocPaperBorder()

        // Spec tables
        pi.sections.forEachIndexed { gi, sec ->
            val groupLines = pi.lines.filter { it.isValid && it.groupIndex == gi }
            val gQty = groupLines.sumOf { it.qty }
            val gSqm = groupLines.sumOf { SqmCalc.total(it.w1, it.h1, it.qty) }
            val gVal = groupLines.sumOf { ManualPricing.lineValue(it) }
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
                    Text(
                        "No glass lines in this specification yet.",
                        Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall, color = DocMuted,
                    )
                }
                groupLines.forEachIndexed { i, l ->
                    Row(
                        Modifier.fillMaxWidth().background(if (i % 2 == 1) DocSurface else Color.White),
                    ) {
                        docCell((i + 1).toString(), Modifier.width(22.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        docCell(l.glassRef.ifBlank { "—" }, Modifier.weight(1.5f))
                        docCell(l.w1.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.h1.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.w2.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.h2.toString(), Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.qty.toString(), Modifier.width(32.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        docCell(num3(SqmCalc.panel(l.w1, l.h1)), Modifier.width(44.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(num3(SqmCalc.total(l.w1, l.h1, l.qty)), Modifier.width(56.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(num(l.price), Modifier.width(52.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(num(ManualPricing.lineValue(l)), Modifier.width(58.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    DocPaperBorder()
                }
                Row(Modifier.fillMaxWidth().background(DocSurface)) {
                    docCell("SPEC SUB-TOTAL", Modifier.weight(1f), bold = true, color = DocAccent)
                    docCell(gQty.toString(), Modifier.width(32.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("", Modifier.width(44.dp))
                    docCell(num3(SqmCalc.round3(gSqm)), Modifier.width(56.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("", Modifier.width(52.dp))
                    docCell(num(Money.round(gVal)), Modifier.width(58.dp), bold = true, color = DocSuccess, align = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            Spacer(Modifier.height(2.dp))
        }

        // Grand spec band
        Row(
            Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "GRAND SPEC TOTAL  •  ${pi.sections.size} Specs  •  QTY: $grandQty  •  TOTAL SQM: ${num3(SqmCalc.round3(grandSqm))}",
                Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 2,
            )
            Text("VALUE: $cur  ", color = Color(0xFFC5D0DE), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
            Text(num(Money.round(grandValue)), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        }

        // Other charges panel
        val chargeRows = mutableListOf<Triple<String, String, String>>()
        pi.charges.filter { it.enabled }.forEach { c ->
            val tpl = proglass.model.ChargeTemplates.byKey(c.key)
            val qty = PiCalc.chargeQty(c, metrics)
            val qtyLabel = when {
                c.key == "DELIVERY" -> "1 TRIP"
                c.key == "WASTAGE" -> "${docFmtPct(c.rate)}%"
                else -> {
                    val q = if (qty == qty.toLong().toDouble()) qty.toLong().toString()
                    else num3(qty).trimEnd('0').trimEnd('.')
                    "$q ${tpl.unit.name}"
                }
            }
            val rateLabel = if (c.key == "WASTAGE") "—" else num(c.rate)
            chargeRows += Triple(tpl.name, "$qtyLabel  ·  Rate: $rateLabel", num(PiCalc.chargeAmount(c, metrics)))
        }
        pi.customCharges.forEach { c -> chargeRows += Triple(c.name, "1  ·  Rate: ${num(c.amount)}", num(c.amount)) }
        if (chargeRows.isNotEmpty()) {
            DocSectionBanner("SUPPLEMENTARY / FABRICATION OTHER CHARGES")
            Column(Modifier.fillMaxWidth().background(DocSurfaceAlt).border(1.dp, DocBorder).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                chargeRows.forEach { (name, mid, amount) ->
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
                    Text("${num(totals.otherCharges)} $cur", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = DocSuccess)
                }
            }
        }

        // Financial waterfall (right-aligned column)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Spacer(Modifier.height(2.dp))
            DocPaperBorder()
            Spacer(Modifier.height(4.dp))
            SummaryTextRow("Glass Materials Total:", "${num(totals.glassValue)} $cur")
            SummaryTextRow("Other Processing/Delivery Total:", "${num(totals.otherCharges)} $cur")
            DocPaperBorder()
            Spacer(Modifier.height(4.dp))
            SummaryTextRow("Estimated Net Subtotal:", "${num(totals.taxable)} $cur", bold = true)
            if (totals.discountAmount > 0) {
                SummaryTextRow("DISCOUNT", "- ${num(totals.discountAmount)} $cur", color = DocDanger)
            }
            if (pi.taxPercent > 0) {
                SummaryTextRow("Standard VAT (${docFmtPct(pi.taxPercent)}%):", "${num(totals.taxAmount)} $cur")
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(0.72f).background(DocAccent).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (pi.taxPercent > 0) "TOTAL EST VALUE (VAT INC):" else "TOTAL EST VALUE:",
                    Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                )
                Text("${num(totals.grandTotal)} $cur", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Terms & conditions
        DocSectionBanner("TERMS & CONDITIONS")
        Column(Modifier.fillMaxWidth().background(DocSurfaceAlt).border(1.dp, DocBorder).padding(8.dp)) {
            if (pi.terms.isBlank()) {
                Text(
                    "No terms configured. Add clauses in the Terms editor above.",
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall, color = DocMuted,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            } else {
                Text(pi.terms, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (pi.notes.isNotBlank()) {
            Text(pi.notes, style = MaterialTheme.typography.bodySmall, color = DocMuted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }

        // Signature cards
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).border(1.dp, DocBorder).background(Color.White).padding(8.dp)) {
                Text("PREPARED BY (ERP AUTHENTICATED)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 6.dp, vertical = 3.dp), maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Text(pi.salesmanName.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Row {
                    Text("Status:", style = MaterialTheme.typography.bodySmall, color = DocMuted)
                    Spacer(Modifier.width(4.dp))
                    Text(pi.status.ifBlank { "Draft" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = docStatusUiColor(pi.status))
                }
            }
            Column(Modifier.weight(1f).border(1.dp, DocBorder).background(Color.White).padding(8.dp)) {
                Text("CLIENT APPROVAL SIGN & MOB NUMBER", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 6.dp, vertical = 3.dp), maxLines = 1)
                Spacer(Modifier.height(6.dp))
                SignRuledLine("Approval Sign:")
                Spacer(Modifier.height(8.dp))
                SignRuledLine("Mobile Number:")
                Spacer(Modifier.height(4.dp))
                Text("Authorized Name & Stamp", style = MaterialTheme.typography.labelSmall, color = DocMuted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            }
        }

        // Footer strip (matches PDF footer)
        DocPaperBorder()
        Row(Modifier.fillMaxWidth()) {
            Text(
                listOfNotNull(pi.number.ifBlank { null }, "Printed ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.US).format(java.util.Date())}").joinToString("  ·  "),
                Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = DocMuted, maxLines = 1,
            )
            Text("Page 1", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = DocMuted)
        }
    }
}

@Composable
fun SummaryTextRow(label: String, value: String, bold: Boolean = false, color: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth(0.72f).padding(vertical = 1.dp)) {
        Text(
            label, Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
            maxLines = 1,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
            maxLines = 1,
        )
    }
}

@Composable
fun SignRuledLine(label: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = DocMuted)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Color(0xFFB9C6D8)))
    }
}
