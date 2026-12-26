package proglass.ui
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import proglass.core.LineCalc
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import proglass.core.CsvIo
import proglass.core.LineImport
import proglass.core.PiCalc
import proglass.core.SqmCalc
import proglass.core.XlsxIo
import proglass.core.inquiryExportRows
import proglass.core.inquiryPdfBytes
import proglass.core.todayStr
import proglass.core.num3
import proglass.model.GlassLine
import proglass.model.Inquiry
import proglass.model.InquiryStatuses
import proglass.model.SpecSection
import proglass.model.ValidationLimits
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InquiryListScreen(
    store: AppStore,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    autoCreate: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var showCreateDialog by remember { mutableStateOf(false) }
    LaunchedEffect(autoCreate) { if (autoCreate) showCreateDialog = true }
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    val filtered = store.inquiries.filter { inq ->
        (statusFilter == "All" || inq.status == statusFilter) &&
            (query.isBlank() ||
                inq.customerName.contains(query, true) || inq.projectName.contains(query, true) ||
                inq.number.contains(query, true) || inq.salesmanName.contains(query, true))
    }.sortedByDescending { it.updatedAt }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Inquiries") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) { Icon(Icons.Filled.Add, "New inquiry") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text("Search customer, project, number…") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            ChipSelectRow(listOf("All") + InquiryStatuses.ALL, statusFilter) { statusFilter = it }
            Spacer(Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Text(
                    if (store.inquiries.isEmpty()) "No inquiries yet. Tap + to create your first inquiry."
                    else "No inquiries match your search/filter.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.id }) { inq ->
                    val (s1, _, pieces) = PiCalc.inquirySqm(inq.lines)
                    GlassCard(Modifier.clickable { onOpen(inq.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            InitialsAvatar(inq.customerName.ifBlank { inq.projectName })
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(inq.number, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    Spacer(Modifier.width(6.dp))
                                    StatusChip(inq.status)
                                }
                                Text(inq.customerName.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(
                                    listOf(
                                        inq.projectName.ifBlank { "Project not set" },
                                        "${inq.lines.count { it.isValid }} lines",
                                        "$pieces pcs",
                                        "${SqmCalc.fmt3(s1)} SQM",
                                        inq.receivedAt,
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                )
                            }
                            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (inq.convertedPiNumber.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Converted → ${inq.convertedPiNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onOpen(inq.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Open") }
                            TextButton(onClick = { scope.launch { store.duplicateInquiry(inq) } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Duplicate") }
                            TextButton(onClick = { scope.launch { store.deleteInquiry(inq.id) } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(70.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        NewInquiryDialog(
            store = store,
            onDismiss = { showCreateDialog = false },
            onCreated = { id ->
                showCreateDialog = false
                onOpen(id)
            },
        )
    }
}


/**
 * Quick-create dialog (screenshot flow): a few fields → "Create & Enter
 * Glass" saves the inquiry and opens the glass-line entry editor.
 */
@Composable
fun NewInquiryDialog(
    store: AppStore,
    onDismiss: () -> Unit,
    onCreated: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var customer by remember { mutableStateOf("") }
    var project by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Received") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    @Composable
    fun FieldLabel(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("New Inquiry", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Creates inquiry & opens the Glass Line Entry View",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldLabel("CUSTOMER / COMPANY")
                    OutlinedTextField(
                        value = customer, onValueChange = { customer = it },
                        placeholder = { Text("e.g. Al Futtaim Facades LLC") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        shape = RoundedCornerShape(14.dp), colors = clayFieldColors(),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldLabel("PROJECT NAME")
                    OutlinedTextField(
                        value = project, onValueChange = { project = it },
                        placeholder = { Text("e.g. Marina Tower Podium") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        shape = RoundedCornerShape(14.dp), colors = clayFieldColors(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FieldLabel("REFERENCE")
                        OutlinedTextField(
                            value = reference, onValueChange = { reference = it },
                            placeholder = { Text("e.g. RFQ-2026-09") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            shape = RoundedCornerShape(14.dp), colors = clayFieldColors(),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FieldLabel("STATUS")
                        ClayDropdown("Status", status, InquiryStatuses.ALL, { status = it }, Modifier.fillMaxWidth())
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldLabel("NOTES")
                    OutlinedTextField(
                        value = notes, onValueChange = { notes = it },
                        placeholder = { Text("e.g. 6mm Clear DGU, tempered edges") },
                        modifier = Modifier.fillMaxWidth(), singleLine = false, minLines = 2,
                        shape = RoundedCornerShape(14.dp), colors = clayFieldColors(),
                    )
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (creating) return@Button
                    val draft = Inquiry(
                        id = proglass.model.newId(),
                        number = "",
                        reference = reference.trim().ifBlank { "Customer Inquiry" },
                        customerName = customer.trim(),
                        projectName = project.trim(),
                        status = InquiryStatuses.normalize(status),
                        notes = notes.trim(),
                        receivedAt = todayStr(),
                        preparedBy = store.userProfile.name,
                        salesmanName = store.userProfile.name,
                        lines = listOf(GlassLine()),
                    )
                    val errors = ValidationLimits.validateInquiry(
                        draft, store.inquiries.map { it.id to it.number },
                    )
                    if (errors.isNotEmpty()) {
                        error = errors.joinToString("\n")
                        return@Button
                    }
                    creating = true
                    scope.launch {
                        val saved = store.saveInquiry(draft)
                        onCreated(saved.id)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            ) { Text(if (creating) "Creating…" else "Create & Enter Glass") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InquiryEditorScreen(
    store: AppStore,
    inquiryId: String?,
    onBack: () -> Unit,
    onConvertedToPi: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val original = remember(inquiryId) { store.inquiries.firstOrNull { it.id == inquiryId } }
    var savedId by remember(inquiryId) { mutableStateOf(original?.id) }
    var number by remember(inquiryId) { mutableStateOf(original?.number ?: store.nextInquiryNumber()) }
    var reference by remember { mutableStateOf(original?.reference ?: "Customer Inquiry") }
    var customer by remember { mutableStateOf(original?.customerName.orEmpty()) }
    var location by remember { mutableStateOf(original?.customerLocation.orEmpty()) }
    var project by remember { mutableStateOf(original?.projectName.orEmpty()) }
    var description by remember { mutableStateOf(original?.projectDescription.orEmpty()) }
    var salesman by remember { mutableStateOf(original?.salesmanName.orEmpty()) }
    var preparedBy by remember { mutableStateOf(original?.preparedBy.orEmpty()) }
    var status by remember { mutableStateOf(original?.status ?: "Received") }
    var priority by remember { mutableStateOf(original?.priority ?: "Normal") }
    var receivedAt by remember { mutableStateOf(original?.receivedAt ?: todayStr()) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    var savedPopup by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var showOtherDetails by remember { mutableStateOf(false) }
    val lines = remember(inquiryId) {
        mutableStateListOf<GlassLine>().apply {
            val src = original?.lines.orEmpty()
            if (src.isEmpty()) add(GlassLine()) else addAll(src)
        }
    }
    var companyId by remember { mutableStateOf(original?.companyId.orEmpty()) }
    val specs = remember(inquiryId) {
        mutableStateListOf<SpecSection>().apply {
            addAll(original?.specs?.takeIf { it.isNotEmpty() } ?: listOf(SpecSection()))
        }
    }

    // Specification builder fields (glass type, panes, spacer…) stay under the
    // header dropdown by default — the editor opens on the glass list/table.
    var collapsedSpecs by remember(inquiryId) { mutableStateOf(specs.indices.toSet()) }
    // Stable callbacks (remembered once per inquiry): keeps table rows
    // skippable so typing in one row never recomposes the whole table.
    val onTableLineChange = remember(inquiryId) {
        { idx: Int, updated: GlassLine -> lines[idx] = updated }
    }
    val onTableLineDelete: (Int) -> Unit = remember(inquiryId) {
        { idx: Int -> lines.removeAt(idx) }
    }

    fun snapshot(id: String = savedId ?: ""): Inquiry = Inquiry(
        id = id, number = number, reference = reference,
        customerName = customer, customerLocation = location,
        projectName = project, projectDescription = description,
        salesmanName = salesman, preparedBy = preparedBy,
        status = InquiryStatuses.normalize(status), priority = priority,
        notes = notes, receivedAt = receivedAt.ifBlank { todayStr() },
        convertedPiNumber = original?.convertedPiNumber.orEmpty(),
        companyId = companyId,
        specs = specs.toList(),
        lines = lines.toList(),
    )

    fun doSave(onSaved: ((Inquiry) -> Unit)? = null) {
        val draft = snapshot()
        val errors = ValidationLimits.validateInquiry(
            draft, store.inquiries.map { it.id to it.number },
        )
        if (errors.isNotEmpty()) {
            message = errors.joinToString("\n")
            return
        }
        scope.launch {
            val saved = store.saveInquiry(draft)
            // Gate success UI on the persist outcome: a failed save shows
            // the root save-error dialog instead of a false success.
            if (store.saveError == null) {
                savedId = saved.id
                number = saved.number
                message = "Saved ${saved.number}"
                savedPopup = "Inquiry ${saved.number} saved successfully."
                onSaved?.invoke(saved)
            }
        }
    }

    @Composable
    fun statusColor(s: String): Color = when (s) {
        "Received" -> MaterialTheme.colorScheme.primary
        "Prepared" -> MaterialTheme.colorScheme.secondary
        "Sent" -> Color(0xFF7C4DFF)
        "Confirmed" -> Color(0xFF2E7D32)
        "Hold" -> Color(0xFFEF6C00)
        else -> MaterialTheme.colorScheme.error
    }

    val totalQty = lines.sumOf { it.qty }
    val (totalS1, totalS2, totalPieces) = PiCalc.inquirySqm(lines.toList())

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${number.ifBlank { "New" }} · ${customer.ifBlank { reference }}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            "Inquiry · ${lines.size} ${if (lines.size == 1) "line" else "lines"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    Button(
                        onClick = { doSave() },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.padding(end = 4.dp).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                    if (savedId != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, "Delete inquiry", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
                .padding(horizontal = 14.dp).padding(top = 10.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Inquiry info card (screenshot: INQ badge, ref/status, fields) ──
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                number.ifBlank { "INQ" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold, color = Color.White,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                customer.ifBlank { reference },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold, maxLines = 1,
                            )
                            Text(
                                listOfNotNull(
                                    "Ref: $reference".takeIf { reference.isNotBlank() },
                                    "Status: $status",
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp))
                                .background(statusColor(status).copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                status,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold, color = statusColor(status),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("CUSTOMER / COMPANY", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(customer, { customer = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("e.g. Al Futtaim Facades LLC") }, shape = RoundedCornerShape(12.dp), colors = clayFieldColors())
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("PROJECT NAME", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(project, { project = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("e.g. Marina Tower Podium") }, shape = RoundedCornerShape(12.dp), colors = clayFieldColors())
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("REFERENCE", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(reference, { reference = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp), colors = clayFieldColors())
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("INQUIRY NO.", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(number, { number = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp), colors = clayFieldColors())
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("NOTES", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), minLines = 1, placeholder = { Text("e.g. 6mm Clear DGU, tempered edges") }, shape = RoundedCornerShape(12.dp), colors = clayFieldColors())
                    }

                    // Status — single row, centred spacing (never wraps to two rows)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("STATUS", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ChipSelectRow(InquiryStatuses.ALL, status) { status = it }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (specs.isNotEmpty()) {
                                    lines.add(GlassLine(groupIndex = specs.lastIndex, sort = lines.size))
                                }
                            },
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Line", fontWeight = FontWeight.Bold)
                        }
                        ImportButton(
                            label = "CSV / Excel",
                            onRows = { rows, kind ->
                                val res = LineImport.fromRows(rows, 0)
                                if (res.lines.isEmpty()) {
                                    message = "No valid glass-size rows found in that $kind file (need GlassRef, W1, H1, W2, H2, Qty)."
                                } else {
                                    lines.addAll(res.lines)
                                    message = "Imported ${res.imported} rows into Specification 1 from $kind file" +
                                        (if (res.skipped > 0) " (${res.skipped} invalid rows skipped)" else "") +
                                        ". SQM calculated automatically."
                                }
                            },
                            onMessage = { message = it },
                        )
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                        ) {
                            Text("Scroll ↔", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }

                    // Other details (collapsed by default — keeps the table visible)
                    Row(Modifier.fillMaxWidth().clickable { showOtherDetails = !showOtherDetails }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Other Details", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Icon(
                            if (showOtherDetails) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (showOtherDetails) "Hide other details" else "Show other details",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (showOtherDetails) {
                        CompanyPickerRow(store.companies, companyId) { company ->
                            companyId = company?.id.orEmpty()
                            if (company != null) {
                                customer = company.name
                                location = company.location
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        ProField("Customer location", location, { location = it })
                        Spacer(Modifier.height(8.dp))
                        ProField("Received (yyyy-MM-dd)", receivedAt, { receivedAt = it })
                        Spacer(Modifier.height(8.dp))
                        ProField("Project description", description, { description = it }, singleLine = false, minLines = 2)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProField("Salesman", salesman, { salesman = it }, Modifier.weight(1f))
                            ProField("Prepared by", preparedBy, { preparedBy = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        ProField("Priority", priority, { priority = it })
                    }

                    if (original?.convertedPiNumber?.isNotBlank() == true) {
                        Text(
                            "Converted to proforma ${original.convertedPiNumber}",
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            // ── Preview (popup) + Export (popup menu) ──
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { showPreview = true },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Preview", fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Box(Modifier.weight(1f)) {
                    val snapNow = snapshot()
                    val rowsNow = inquiryExportRows(snapNow)
                    ExportBar(
                        baseName = number.ifBlank { "Inquiry" },
                        xlsx = { XlsxIo.write(listOf(XlsxIo.Sheet("Inquiry", rowsNow))) },
                        csv = { rowsNow },
                        pdf = {
                            val (n, l, tr) = letterheadOf(store)
                            inquiryPdfBytes(snapNow, n, l, tr, store.companyById(companyId)?.name.orEmpty())
                        },
                    )
                }
            }

            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }

            Text(
                "Glass sizes are grouped under specifications — each specification heading prints on the inquiry PDF. " +
                    "Prices are never captured on inquiries; SQM and Total SQM calculate automatically (0.5 m² minimum per panel).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ── Specification chain: heading FIRST, generator, then glass table ──
            specs.toList().forEachIndexed { specIdx, sec ->
                val specLineIndexes = lines.mapIndexed { i, l -> i to l }.filter { it.second.groupIndex == specIdx }
                val specMetrics = specLineIndexes.map { LineCalc.metrics(it.second, sec.perimeterFactor) }
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Specification ${specIdx + 1}: ${sec.displaySpecLabel.ifBlank { sec.name }.ifBlank { "Glass specification" }}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                )
                                Text(
                                    "${specLineIndexes.size} ${if (specLineIndexes.size == 1) "line" else "lines"} · Qty ${specLineIndexes.sumOf { it.second.qty }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (specs.size > 1) {
                                IconButton(onClick = {
                                    specs.removeAt(specIdx)
                                    val kept = lines.mapNotNull { l ->
                                        when {
                                            l.groupIndex == specIdx -> null
                                            l.groupIndex > specIdx -> l.copy(groupIndex = l.groupIndex - 1)
                                            else -> l
                                        }
                                    }
                                    lines.clear()
                                    lines.addAll(if (kept.isEmpty()) listOf(GlassLine()) else kept)
                                }) {
                                    Icon(Icons.Filled.Delete, "Remove specification", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            IconButton(onClick = {
                                collapsedSpecs = if (specIdx in collapsedSpecs) collapsedSpecs - specIdx else collapsedSpecs + specIdx
                            }) {
                                Icon(
                                    if (specIdx in collapsedSpecs) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                                    contentDescription = if (specIdx in collapsedSpecs) "Show specification builder" else "Hide specification builder",
                                )
                            }
                        }

                        if (specIdx !in collapsedSpecs) {
                            ProField("Spec name", sec.name, { specs[specIdx] = sec.copy(name = it) })
                            // Full Step-4 spec generator, duplicated from Proforma Step 4:
                            // glass type + per-pane thickness/colour/finish + separate spacer.
                            SpecBuildEditor(sec = sec, onChange = { specs[specIdx] = it }, showPerimeter = true)
                            ImportButton(
                                label = "Import Excel/CSV sizes into Specification ${specIdx + 1}",
                                onRows = { rows, kind ->
                                    val res = LineImport.fromRows(rows, specIdx)
                                    if (res.lines.isEmpty()) {
                                        message = "No valid glass-size rows found in that $kind file (need GlassRef, W1, H1, W2, H2, Qty)."
                                    } else {
                                        lines.addAll(res.lines)
                                        message = "Imported ${res.imported} rows into Specification ${specIdx + 1} from $kind file" +
                                            (if (res.skipped > 0) " (${res.skipped} invalid rows skipped)" else "") +
                                            ". SQM calculated automatically."
                                    }
                                },
                                onMessage = { message = it },
                            )
                        }

                        // Compact glass entry table — maximum rows visible on mobile.
                        GlassLineTable(
                            indexedLines = specLineIndexes,
                            showPrice = false,
                            currency = "",
                            perimeterFactor = sec.perimeterFactor,
                            onLineChange = onTableLineChange,
                            onDelete = onTableLineDelete,
                        )
                        AddGlassLineControls(
                            lineCount = specLineIndexes.size,
                            onAddOne = { lines.add(GlassLine(groupIndex = specIdx, sort = lines.size)) },
                            onAddMany = { n ->
                                repeat(n) { lines.add(GlassLine(groupIndex = specIdx, sort = lines.size)) }
                                message = "$n empty ${if (n == 1) "row" else "rows"} added to Specification ${specIdx + 1}."
                            },
                        )
                        DocStatsBar(
                            stats = listOf(
                                "LINES" to specLineIndexes.size.toString(),
                                "QTY" to specLineIndexes.sumOf { it.second.qty }.toString(),
                                "SQM P1" to SqmCalc.fmt3(specMetrics.sumOf { it.totalSqm }),
                                "SQM P2" to SqmCalc.fmt3(specMetrics.sumOf { it.totalSqm2 }),
                                "LM" to SqmCalc.fmt3(specMetrics.sumOf { it.lm1 + it.lm2 }),
                            ),
                        )
                    }
                }
            }
            AddLineButton("Add specification") {
                specs.add(SpecSection(name = "Spec ${specs.size + 1}"))
            }

            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total pieces", fontWeight = FontWeight.SemiBold)
                    Text(totalPieces.toString(), fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total SQM (pane 1, billed)")
                    Text(SqmCalc.fmt3(totalS1), fontWeight = FontWeight.Bold)
                }
                if (totalS2 > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total SQM (pane 2, billed)")
                        Text(SqmCalc.fmt3(totalS2))
                    }
                }
            }

            Button(
                onClick = { doSave() },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Save Inquiry", fontWeight = FontWeight.Bold) }

            OutlinedButton(
                onClick = {
                    doSave { saved ->
                        scope.launch {
                            val pi = store.convertInquiryToProforma(saved)
                            onConvertedToPi(pi.id)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.secondary),
            ) { Text("Convert to Proforma Invoice", fontWeight = FontWeight.SemiBold) }

            Spacer(Modifier.height(24.dp))
        }
    }

    // Document preview as a PDF-style popup (not a long inline page).
    if (showPreview) {
        DocumentPreviewDialog(
            title = "Inquiry Preview — $number",
            onDismiss = { showPreview = false },
        ) {
            InquiryDocumentPreview(
                companyName = store.companyName,
                companyLocation = store.companyLocation,
                companyTrn = store.companyTrn,
                reference = reference,
                number = number.ifBlank { "—" },
                receivedAt = receivedAt,
                customer = customer,
                location = location,
                project = project,
                description = description,
                salesman = salesman,
                preparedBy = preparedBy,
                status = status,
                priority = priority,
                specs = specs.toList(),
                lines = lines.toList(),
                convertedPi = original?.convertedPiNumber.orEmpty(),
            )
        }
    }

    savedPopup?.let { msg ->
        SaveSuccessDialog(title = "Inquiry Saved", message = msg) { savedPopup = null }
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = "Delete inquiry?",
            message = "This permanently deletes inquiry $number and its glass lines from this device.",
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    savedId?.let { store.deleteInquiry(it) }
                    onBack()
                }
            },
        )
    }
}

@Composable
fun InquiryDocumentPreview(
    companyName: String,
    companyLocation: String,
    companyTrn: String,
    reference: String,
    number: String,
    receivedAt: String,
    customer: String,
    location: String,
    project: String,
    description: String,
    salesman: String,
    preparedBy: String,
    status: String,
    priority: String,
    specs: List<SpecSection>,
    lines: List<GlassLine>,
    convertedPi: String,
) {
    val valid = lines.filter { it.isValid }
    val (totalS1, _, totalPieces) = PiCalc.inquirySqm(lines)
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
                Text(if (companyLocation.isBlank()) "• www.proglass-automation.com" else "$companyLocation • www.proglass-automation.com", style = MaterialTheme.typography.labelSmall, color = DocMuted)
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
                Text("Inquiry", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
                DocPaperBorder()
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("Ref No:", style = MaterialTheme.typography.labelSmall, color = DocMuted)
                    Spacer(Modifier.weight(1f))
                    Text(number.ifBlank { "—" }, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Date:", style = MaterialTheme.typography.labelSmall, color = DocMuted)
                    Spacer(Modifier.weight(1f))
                    Text(docFmtDate(receivedAt), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(DocAccent))

        DocInfoCard(
            "CLIENT / BILL TO",
            listOf(
                "CUSTOMER NAME" to customer,
                "CUSTOMER LOCATION" to location,
                "PREPARED BY" to preparedBy,
                "REFERENCE" to reference,
            ),
        )
        DocInfoCard(
            "PROJECT ESTIMATE METRIC",
            listOf(
                "PROJECT NAME" to project,
                "PROJECT DESCRIPTION" to description,
                "ASSIGNED SALESMAN" to salesman,
                "RECEIVED" to docFmtDate(receivedAt),
                "STATUS" to "$status • $priority",
            ),
        )
        DocPaperBorder()

        val specList = specs.ifEmpty { listOf(SpecSection()) }
        specList.forEachIndexed { gi, sec ->
            val groupLines = lines.filter { it.isValid && it.groupIndex == gi }
            val gQty = groupLines.sumOf { it.qty }
            val gSqm = groupLines.sumOf { SqmCalc.total(it.w1, it.h1, it.qty) }
            val heading = sec.displaySpecLabel.ifBlank { sec.name }.ifBlank { project.ifBlank { "Scope of Supply" } }
            DocSectionBanner("Specification ${gi + 1}: $heading")
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().background(DocAccent)) {
                    docCell("#", Modifier.width(22.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("GLASS REF", Modifier.weight(1.5f), bold = true, color = Color.White)
                    docCell("W1", Modifier.width(34.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("H1", Modifier.width(34.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("W2", Modifier.width(34.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("H2", Modifier.width(34.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("QTY", Modifier.width(36.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("SQM", Modifier.width(52.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                    docCell("TOTAL SQM", Modifier.width(64.dp), bold = true, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.End)
                }
                if (groupLines.isEmpty()) {
                    Text(
                        "No glass lines in this specification yet.",
                        Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall, color = DocMuted,
                    )
                }
                groupLines.forEachIndexed { i, l ->
                    Row(Modifier.fillMaxWidth().background(if (i % 2 == 1) DocSurface else Color.White)) {
                        docCell((i + 1).toString(), Modifier.width(22.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        docCell(l.glassRef.ifBlank { "—" }, Modifier.weight(1.5f))
                        docCell(l.w1.toString(), Modifier.width(34.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.h1.toString(), Modifier.width(34.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.w2.toString(), Modifier.width(34.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.h2.toString(), Modifier.width(34.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(l.qty.toString(), Modifier.width(36.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        docCell(num3(SqmCalc.panel(l.w1, l.h1)), Modifier.width(52.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                        docCell(num3(SqmCalc.total(l.w1, l.h1, l.qty)), Modifier.width(64.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    DocPaperBorder()
                }
                Row(Modifier.fillMaxWidth().background(DocSurface)) {
                    docCell("SPEC SUB-TOTAL", Modifier.weight(1f), bold = true, color = DocAccent)
                    docCell(gQty.toString(), Modifier.width(36.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.Center)
                    docCell("", Modifier.width(52.dp))
                    docCell(num3(SqmCalc.round3(gSqm)), Modifier.width(64.dp), bold = true, align = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            Spacer(Modifier.height(2.dp))
        }

        Row(
            Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "TOTAL SCOPE   •   QTY: $totalPieces   •   TOTAL SQM: ${num3(totalS1)}",
                Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1,
            )
        }

        if (convertedPi.isNotBlank()) {
            Text("Converted to proforma $convertedPi", style = MaterialTheme.typography.bodySmall, color = DocMuted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).border(1.dp, DocBorder).background(Color.White).padding(8.dp)) {
                Text("PREPARED BY (ERP AUTHENTICATED)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.fillMaxWidth().background(DocAccent).padding(horizontal = 6.dp, vertical = 3.dp), maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Text(preparedBy.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                if (salesman.isNotBlank()) {
                    Text("Salesman: $salesman", style = MaterialTheme.typography.bodySmall, color = DocMuted)
                }
                Row {
                    Text("Status:", style = MaterialTheme.typography.bodySmall, color = DocMuted)
                    Spacer(Modifier.width(4.dp))
                    Text(status.ifBlank { "Received" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = docStatusUiColor(status))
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

        DocPaperBorder()
        Row(Modifier.fillMaxWidth()) {
            Text(
                listOfNotNull(number.ifBlank { null }, "Printed ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.US).format(java.util.Date())}").joinToString("  ·  "),
                Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = DocMuted, maxLines = 1,
            )
            Text("Page 1", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = DocMuted)
        }
    }
}
