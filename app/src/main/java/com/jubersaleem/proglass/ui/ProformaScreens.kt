package com.jubersaleem.proglass.ui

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
import com.jubersaleem.proglass.core.AppStore
import com.jubersaleem.proglass.core.LineCalc
import com.jubersaleem.proglass.core.LineImport
import com.jubersaleem.proglass.core.Money
import com.jubersaleem.proglass.core.PiCalc
import com.jubersaleem.proglass.core.PricingCalc
import com.jubersaleem.proglass.core.SqmCalc
import com.jubersaleem.proglass.core.XlsxIo
import com.jubersaleem.proglass.core.proformaChargesRows
import com.jubersaleem.proglass.core.proformaLinesRows
import com.jubersaleem.proglass.core.proformaPdfBytes
import com.jubersaleem.proglass.core.proformaSummaryRows
import com.jubersaleem.proglass.core.todayStr
import com.jubersaleem.proglass.model.ChargeState
import com.jubersaleem.proglass.model.ChargeTemplates
import com.jubersaleem.proglass.model.ChargeUnit
import com.jubersaleem.proglass.model.CustomCharge
import com.jubersaleem.proglass.model.GlassLine
import com.jubersaleem.proglass.model.GlassTypes
import com.jubersaleem.proglass.model.PiStatuses
import com.jubersaleem.proglass.model.PricingSection
import com.jubersaleem.proglass.model.ProformaInvoice
import com.jubersaleem.proglass.model.ValidationLimits
import com.jubersaleem.proglass.model.newId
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
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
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
private val WIZARD_STEPS = listOf("1 Pricing · Step 4", "2 Items · Step 5", "3 Charges · Step 6", "4 Summary")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProformaEditorScreen(
    store: AppStore,
    proformaId: String?,
    onBack: () -> Unit,
    onOpenOptimizer: () -> Unit,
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
    var discountPercent by remember { mutableStateOf(original?.discountPercent ?: 0.0) }
    var taxPercent by remember { mutableStateOf(original?.taxPercent ?: store.defaultTaxPercent) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var termsText by remember { mutableStateOf(original?.terms.orEmpty()) }
    var step by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val sections = remember(proformaId) {
        mutableStateListOf<PricingSection>().apply {
            addAll(original?.sections?.takeIf { it.isNotEmpty() } ?: listOf(PricingSection()))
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
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent,
                        ),
                    ) { Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                }
            }
            Spacer(Modifier.height(10.dp))

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (step) {
                    0 -> Step4Pricing(
                        sections = sections,
                        currency = currency,
                        onChange = { idx, sec -> sections[idx] = sec },
                        onAdd = {
                            sections.add(PricingSection(name = "Spec ${sections.size + 1}"))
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
                        "Excel: Items, Charges and Summary sheets. CSV: item grid. PDF: client-ready document with pricing basis and charges.",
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
                        pdf = { proformaPdfBytes(snap) },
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

// ── Step 4: Pricing estimator ───────────────────────────────────────────────

@Composable
private fun Step4Pricing(
    sections: List<PricingSection>,
    currency: String,
    onChange: (Int, PricingSection) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
) {
    Text(
        "Step 4 — Pricing estimator (ported from the desktop reference). " +
            "Estimated rate = cost basis × (1 + margin%). Panels ≥ 4 SQM use the surcharge rate in Step 5.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    sections.forEachIndexed { idx, sec ->
        PricingSectionCard(idx, sec, currency, onChange = { onChange(idx, it) }, onRemove = { onRemove(idx) }, canRemove = sections.size > 1)
    }
    AddLineButton("Add spec section") { onAdd() }
}

@Composable
private fun PricingSectionCard(
    index: Int,
    sec: PricingSection,
    currency: String,
    onChange: (PricingSection) -> Unit,
    onRemove: () -> Unit,
    canRemove: Boolean,
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var nameText by remember(sec.id) { mutableStateOf(sec.name) }
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it; onChange(sec.copy(name = it)) },
                label = { Text("Section name") }, modifier = Modifier.weight(1f), singleLine = true,
            )
            if (canRemove) {
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, "Remove section", tint = MaterialTheme.colorScheme.error) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Glass type", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        ChipSelectRow(GlassTypes.ALL, sec.glassType) { onChange(sec.copy(glassType = it)) }
        Spacer(Modifier.height(8.dp))
        ProField("Spec label (e.g. 6mm Clear FT + 12 ASP + 6mm Bronze)", sec.specLabel, { onChange(sec.copy(specLabel = it)) })
        Spacer(Modifier.height(8.dp))
        ProField("Thickness / build", sec.thicknessLabel, { onChange(sec.copy(thicknessLabel = it)) })
        Spacer(Modifier.height(10.dp))

        // Price fields per glass type (reference Step 4 panels).
        when (sec.glassType) {
            GlassTypes.SGU -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DoubleField("Base price/sqm", sec.price1, { onChange(sec.copy(price1 = it)) }, Modifier.weight(1f))
                DoubleField("Cutting/sqm", sec.cuttingCost, { onChange(sec.copy(cuttingCost = it)) }, Modifier.weight(1f))
                DoubleField("Tempering/sqm", sec.temperingCost, { onChange(sec.copy(temperingCost = it)) }, Modifier.weight(1f))
            }
            GlassTypes.DGU -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("Outer price/sqm", sec.price1, { onChange(sec.copy(price1 = it)) }, Modifier.weight(1f))
                    DoubleField("Inner price/sqm", sec.price2, { onChange(sec.copy(price2 = it)) }, Modifier.weight(1f))
                }
                DoubleField("Spacer price/sqm", sec.spacerPrice, { onChange(sec.copy(spacerPrice = it)) })
            }
            GlassTypes.LAM -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("Outer price/sqm", sec.price1, { onChange(sec.copy(price1 = it)) }, Modifier.weight(1f))
                    DoubleField("Inner price/sqm", sec.price2, { onChange(sec.copy(price2 = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("PVB rate/sqm", sec.pvbRate, { onChange(sec.copy(pvbRate = it)) }, Modifier.weight(1f))
                    DoubleField("Cutting (total)/sqm", sec.cuttingCost, { onChange(sec.copy(cuttingCost = it)) }, Modifier.weight(1f))
                }
                DoubleField("Tempering (total)/sqm", sec.temperingCost, { onChange(sec.copy(temperingCost = it)) })
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { // DGU+LAM
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("Outer price/sqm", sec.price1, { onChange(sec.copy(price1 = it)) }, Modifier.weight(1f))
                    DoubleField("Lam. pane price/sqm (each)", sec.price3, { onChange(sec.copy(price3 = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("Spacer/sqm", sec.spacerPrice, { onChange(sec.copy(spacerPrice = it)) }, Modifier.weight(1f))
                    DoubleField("Interlayer/sqm", sec.interlayerPrice, { onChange(sec.copy(interlayerPrice = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleField("Cutting total/sqm", sec.cuttingCost, { onChange(sec.copy(cuttingCost = it)) }, Modifier.weight(1f))
                    DoubleField("Tempering total/sqm", sec.temperingCost, { onChange(sec.copy(temperingCost = it)) }, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DoubleField("Yield factor", sec.yieldFactor, { onChange(sec.copy(yieldFactor = it)) }, Modifier.weight(1f))
            DoubleField("Margin %", sec.marginPercent, { onChange(sec.copy(marginPercent = it)) }, Modifier.weight(1f))
        }
        PricingCalc.yieldWarning(sec)?.let {
            Spacer(Modifier.height(6.dp))
            Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DoubleField("Surcharge % (≥4 SQM)", sec.surchargePercent, { onChange(sec.copy(surchargePercent = it)) }, Modifier.weight(1f))
            IntField("Perimeter factor (LM)", sec.perimeterFactor, { onChange(sec.copy(perimeterFactor = it.coerceAtLeast(1))) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        DoubleField(
            "Manual base rate/sqm (0 = use estimate)",
            sec.manualBaseRate ?: 0.0,
            { v -> onChange(sec.copy(manualBaseRate = if (v > 0) v else null)) },
        )
        Spacer(Modifier.height(10.dp))
        // Live estimate readout (basis → rate, exactly like the reference).
        GlassCard {
            Text("${sec.name} · ${sec.glassType} · ${sec.thicknessLabel}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Cost basis (pre-margin)", style = MaterialTheme.typography.bodySmall)
                Text(Money.fmt(PricingCalc.basis(sec), currency), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Estimated rate/sqm", style = MaterialTheme.typography.bodySmall)
                Text(Money.fmt(PricingCalc.estimatedRate(sec), currency), fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Base rate used in Step 5", style = MaterialTheme.typography.bodySmall)
                Text(Money.fmt(PricingCalc.baseRate(sec), currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Surcharge rate (≥ 4 SQM)", style = MaterialTheme.typography.bodySmall)
                Text(Money.fmt(PricingCalc.surchargeRate(sec), currency), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ── Step 5: Item grid ───────────────────────────────────────────────────────

@Composable
private fun Step5Items(
    snapshot: ProformaInvoice,
    sections: List<PricingSection>,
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
        "Step 5 — Dimension grid (ported from the desktop reference). " +
            "SQM uses the 0.5 m² billable floor; Value = Total SQM × Rate. Rates auto-fill from Step 4 (surcharge ≥ 4 SQM) and can be overridden per row.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onOpenOptimizer, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.ContentCut, contentDescription = null)
        Text("  Open Cutting Optimization for these sizes")
    }
    sections.forEachIndexed { groupIdx, sec ->
        val groupLineIndexes = lines.mapIndexed { i, l -> i to l }.filter { it.second.groupIndex == groupIdx }
        val groupValue = groupLineIndexes.sumOf { PricingCalc.lineValue(it.second, sec) }
        val groupSqm = groupLineIndexes.sumOf {
            LineCalc.metrics(it.second, sec.perimeterFactor).totalSqm
        }
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${sec.name} · ${sec.glassType}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOf(sec.specLabel, sec.thicknessLabel).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(Money.fmt(groupValue, currency), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                "Base ${Money.fmtRate(PricingCalc.baseRate(sec))}/sqm · Surcharge ${Money.fmtRate(PricingCalc.surchargeRate(sec))}/sqm · ${SqmCalc.fmt3(groupSqm)} SQM",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            ImportButton(
                label = "Import Excel/CSV sizes into ${sec.name}",
                onRows = { rows, kind ->
                    val res = LineImport.fromRows(rows, groupIdx)
                    if (res.lines.isEmpty()) onMessage("No valid rows in that $kind file.")
                    else {
                        onImportLines(groupIdx, res.lines)
                        onMessage("Imported ${res.imported} rows (${res.skipped} skipped). SQM & rates calculated automatically.")
                    }
                },
                onMessage = onMessage,
            )
        }
        groupLineIndexes.forEach { (lineIdx, line) ->
            LineItemEditor(
                line = line, section = sec, currency = currency,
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
    metrics: com.jubersaleem.proglass.core.PiMetrics,
    currency: String,
    sections: List<PricingSection>,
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
    onSave: () -> Unit,
) {
    val totals = PiCalc.totals(pi)
    GlassCard {
        SectionTitle("Invoice details")
        Spacer(Modifier.height(8.dp))
        ProField("Proforma No.", number, onNumber)
        Spacer(Modifier.height(8.dp))
        ProField("Customer *", customer, onCustomer)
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

    if (errors.isNotEmpty()) {
        GlassCard {
            Text("Before saving, please fix:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            errors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
    }

    GlassCard {
        SectionTitle("Summary")
        Spacer(Modifier.height(6.dp))
        fun row(label: String, value: Double, bold: Boolean = false) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
                Text(Money.fmt(value, currency), fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        }
        row("Glass value (Step 5)", totals.glassValue)
        row("Other charges (Step 6)", totals.otherCharges)
        row("Subtotal", totals.subtotal)
        if (discountPercent > 0) row("Discount (${discountPercent}%)", -totals.discountAmount)
        row("Taxable amount", totals.taxable)
        row("Tax (${currency} ${taxPercent}%)", totals.taxAmount)
        Spacer(Modifier.height(6.dp))
        row("GRAND TOTAL", totals.grandTotal, bold = true)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Save Proforma Invoice") }
    }
}
