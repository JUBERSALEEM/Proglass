package proglass.ui
import androidx.compose.runtime.key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import proglass.core.AppStore
import proglass.core.Money
import proglass.core.SqmCalc
import proglass.core.XlsxIo
import proglass.core.optimizationCutsRows
import proglass.core.optimizationPdfBytes
import proglass.core.optimizationRows
import proglass.model.StockSheet
import proglass.model.newId
import proglass.optimize.MarginProfile
import proglass.optimize.OptResult
import proglass.optimize.OptSettings
import proglass.optimize.Optimizer
import proglass.optimize.PieceSpec
import proglass.optimize.PlatePattern
import proglass.optimize.SplitRule
import proglass.optimize.StockSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptimizationScreen(store: AppStore, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val initialStockIds = remember { store.stocks.map { it.id }.toSet() }
    val stocks = remember {
        mutableStateListOf<StockSheet>().apply { addAll(store.stocks) }
    }
    val pieces = remember {
        mutableStateListOf<PieceSpec>().apply {
            add(PieceSpec(newId(), "1200x1500", 1200, 1500, 10, 6, "Clear"))
        }
    }
    var allowRotation by remember { mutableStateOf(true) }
    // Remembered once: avoids rebuilding option lists on every recomposition
    // (keeps the settings dropdowns opening instantly).
    val patternLabels = remember { PlatePattern.entries.map { it.label() } }
    val splitLabels = remember { listOf("Area fit", "Long axis first", "Short axis first") }
    var pattern by remember { mutableStateOf(PlatePattern.YIELD) }
    var splitRule by remember { mutableStateOf(SplitRule.AREA_FIT) }
    var multiStart by remember { mutableStateOf(true) }
    var customMarginsOn by remember { mutableStateOf(false) }
    var mLeft by remember { mutableStateOf(15) }; var mRight by remember { mutableStateOf(15) }
    var mTop by remember { mutableStateOf(15) }; var mBottom by remember { mutableStateOf(15) }
    var mKerf by remember { mutableStateOf(3) }; var mBreakout by remember { mutableStateOf(15) }
    var importThickness by remember { mutableStateOf(6) }

    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<OptResult?>(null) }
    var resultPieces by remember { mutableStateOf<List<PieceSpec>>(emptyList()) }
    var resultStocksCost by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var message by remember { mutableStateOf<String?>(null) }
    var showInqPicker by remember { mutableStateOf(false) }
    var showPiPicker by remember { mutableStateOf(false) }
    var selectedSheet by remember { mutableStateOf(0) }

    fun thicknessFromLabel(label: String): Int =
        Regex("""(\d+)\s*mm""").find(label.lowercase())?.groupValues?.get(1)?.toIntOrNull() ?: importThickness

    fun addInquiryPieces(inqId: String) {
        val inq = store.inquiries.firstOrNull { it.id == inqId } ?: return
        inq.lines.filter { it.isValid }.forEach { l ->
            pieces.add(PieceSpec(newId(), "${l.glassRef.ifBlank { "Inquiry" }} ${l.w1}x${l.h1}", l.w1, l.h1, l.qty, importThickness, ""))
            if (l.w2 > 0 && l.h2 > 0) pieces.add(PieceSpec(newId(), "${l.glassRef.ifBlank { "Inquiry" }} ${l.w2}x${l.h2} P2", l.w2, l.h2, l.qty, importThickness, ""))
        }
        showInqPicker = false
        message = "Pieces added from ${inq.number}. Pieces are matched to stock by thickness (colour auto-matched) at run time."
    }

    fun addProformaPieces(piId: String) {
        val pi = store.proformas.firstOrNull { it.id == piId } ?: return
        pi.lines.filter { it.isValid }.forEach { l ->
            val sec = pi.sections.getOrNull(l.groupIndex)
            val th = thicknessFromLabel(sec?.displaySpecLabel.orEmpty())
            pieces.add(PieceSpec(newId(), "${l.glassRef.ifBlank { "PI" }} ${l.w1}x${l.h1}", l.w1, l.h1, l.qty, th, ""))
            if (l.w2 > 0 && l.h2 > 0) pieces.add(PieceSpec(newId(), "${l.glassRef.ifBlank { "PI" }} ${l.w2}x${l.h2} P2", l.w2, l.h2, l.qty, th, ""))
        }
        showPiPicker = false
        message = "Pieces added from ${pi.number}."
    }

    fun saveStocks() {
        scope.launch {
            stocks.forEach { store.saveStock(it) }
            initialStockIds.filter { id -> stocks.none { it.id == id } }.forEach { store.deleteStock(it) }
            message = "Stock list saved on this device."
        }
    }

    fun run() {
        val validPieces = pieces.filter { it.widthMm > 0 && it.heightMm > 0 && it.qty > 0 }
        val validStocks = stocks.filter { it.widthMm > 0 && it.heightMm > 0 }
        if (validPieces.isEmpty()) { message = "Add at least one piece size with W, H and Qty."; return }
        if (validStocks.isEmpty()) { message = "Add at least one stock sheet size."; return }
        // Auto-match piece colour to a stock of the same thickness when needed.
        val matchedPieces = validPieces.map { p ->
            val hasExact = validStocks.any { it.materialKey == p.materialKey }
            if (hasExact) p else {
                val byThickness = validStocks.firstOrNull { it.thicknessMm == p.thicknessMm }
                if (byThickness != null) p.copy(color = byThickness.color) else p
            }
        }
        val stockSpecs = validStocks.map {
            StockSpec(it.id, it.label, it.widthMm, it.heightMm, it.thicknessMm, it.color, it.maxSheets, it.costPerSheet)
        }
        val margins = if (customMarginsOn) MarginProfile(
            thicknessMm = 6, leftMm = mLeft, rightMm = mRight, topMm = mTop, bottomMm = mBottom,
            kerfMm = mKerf, minBreakoutMm = mBreakout,
        ) else null
        val settings = OptSettings(
            allowRotation = allowRotation, pattern = pattern, splitRule = splitRule,
            customMargins = margins, multiStart = multiStart,
        )
        running = true; progress = 0f; progressLabel = "Preparing…"; result = null
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                Optimizer.optimize(matchedPieces, stockSpecs, settings, onProgress = { f, label ->
                    progress = f; progressLabel = label
                })
            }
            result = res
            resultPieces = matchedPieces
            resultStocksCost = validStocks.associate { it.label to it.costPerSheet }
            selectedSheet = 0
            running = false
            progress = 1f
            message = if (res.unplacedCount > 0)
                "Run complete: ${res.newSheets.size} sheet(s), ${res.unplacedCount} piece(s) could not be placed — check stock sizes/limits."
            else "Run complete: ${res.newSheets.size} sheet(s), all pieces placed."
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cutting Optimization") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Guillotine optimizer ported from the desktop reference engine: house margins by thickness " +
                    "(≤6mm: 15mm · 7–8mm: 30mm · ≥9mm: 50/50/0/50), kerf 3–4mm, rotation, " +
                    "multi-strategy search, remnant reuse and recorded cut steps.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ══ Stocks ══
            GlassCard {
                SectionTitle("Stock sheets")
                Text("Max sheets = 0 means unlimited. Sheets are grouped by thickness + colour.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                stocks.toList().forEachIndexed { idx, s ->
                    key(s.id) {
                        StockRowEditor(
                            stock = s,
                            onChange = { stocks[idx] = it },
                            onDelete = { stocks.removeAt(idx) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                AddLineButton("Add stock sheet") { stocks.add(StockSheet(label = "New stock ${stocks.size + 1}")) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { saveStocks() }, modifier = Modifier.fillMaxWidth()) { Text("Save stock list") }
            }

            // ══ Pieces ══
            GlassCard {
                SectionTitle("Pieces to cut")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntField("Import thickness (mm)", importThickness, { importThickness = it.coerceIn(1, 50) }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showInqPicker = true }, Modifier.weight(1f)) { Text("From Inquiry…") }
                    OutlinedButton(onClick = { showPiPicker = true }, Modifier.weight(1f)) { Text("From Proforma…") }
                }
                Spacer(Modifier.height(8.dp))
                pieces.toList().forEachIndexed { idx, p ->
                    key(p.id) {
                        PieceRowEditor(p, onChange = { pieces[idx] = it }, onDelete = { pieces.removeAt(idx) })
                    }
                    Spacer(Modifier.height(8.dp))
                }
                AddLineButton("Add piece size") {
                    pieces.add(PieceSpec(newId(), "New piece", 1000, 1000, 1, importThickness, "Clear"))
                }
            }

            // ══ Settings ══
            GlassCard {
                SectionTitle("Optimizer settings")
                ToggleRow("Allow rotation (90°)", allowRotation) { allowRotation = it }
                ToggleRow("Multi-strategy search (recommended)", multiStart) { multiStart = it }
                Spacer(Modifier.height(8.dp))
                SimpleDropdown(
                    label = "Winning-plan goal",
                    value = pattern.label(),
                    options = patternLabels,
                    onSelect = { label -> pattern = PlatePattern.entries.first { it.label() == label } },
                )
                Spacer(Modifier.height(8.dp))
                SimpleDropdown(
                    label = "Guillotine split rule",
                    value = when (splitRule) {
                        SplitRule.AREA_FIT -> "Area fit"
                        SplitRule.LONG_AXIS_FIRST -> "Long axis first"
                        SplitRule.SHORT_AXIS_FIRST -> "Short axis first"
                    },
                    options = splitLabels,
                    onSelect = { sel ->
                        splitRule = when (sel) {
                            "Long axis first" -> SplitRule.LONG_AXIS_FIRST
                            "Short axis first" -> SplitRule.SHORT_AXIS_FIRST
                            else -> SplitRule.AREA_FIT
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Custom margins (override house table)", customMarginsOn) { customMarginsOn = it }
                if (customMarginsOn) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IntField("Left", mLeft, { mLeft = it }, Modifier.weight(1f))
                        IntField("Right", mRight, { mRight = it }, Modifier.weight(1f))
                        IntField("Top", mTop, { mTop = it }, Modifier.weight(1f))
                        IntField("Bottom", mBottom, { mBottom = it }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IntField("Kerf", mKerf, { mKerf = it }, Modifier.weight(1f))
                        IntField("Min breakout", mBreakout, { mBreakout = it }, Modifier.weight(1f))
                    }
                } else {
                    Text(
                        "House margins apply per thickness. Thick glass (≥9mm) uses LM/RM/BM 50mm, TM 0mm, breakout 50mm.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (running) {
                Column {
                    Text(progressLabel, style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
            Button(onClick = { run() }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
                Text(if (running) "Optimizing…" else "Run Optimization")
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }

            // ══ Results ══
            result?.let { res ->
                val breakout = if (customMarginsOn) mBreakout else 15
                val remnants = Optimizer.remnantsOf(res, breakout)
                val stockCost = res.newSheets.sumOf { resultStocksCost[it.stockLabel] ?: 0.0 }
                GlassCard {
                    SectionTitle("Result summary")
                    Spacer(Modifier.height(6.dp))
                    ResultKvRow("Pieces placed", "${res.totalPlaced} / ${res.totalPieces}")
                    ResultKvRow("Sheets used (new stock)", res.newSheets.size.toString(), true)
                    ResultKvRow("Remnant sheets reused", res.remnantSheets.size.toString())
                    ResultKvRow("Overall utilisation", String.format("%.2f%%", res.overallUtilization * 100), true)
                    ResultKvRow("Stock area", "${SqmCalc.fmt3(res.totalStockSqm)} SQM")
                    ResultKvRow("Waste (incl. margins/kerf)", "${SqmCalc.fmt3(res.wasteSqm)} SQM")
                    ResultKvRow("Total cuts", res.totalCutSteps.toString())
                    if (stockCost > 0) ResultKvRow("Stock cost estimate", Money.fmt(stockCost, store.currency))
                    if (res.unplaced.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("⚠ Unplaced pieces — add stock or raise sheet limits:", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        res.unplaced.forEach { u ->
                            Text("• ${u.piece.label} ${u.piece.widthMm}x${u.piece.heightMm} × ${u.remainingQty}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (remnants.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Remnants ≥ ${breakout}mm (usable offcuts):", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        remnants.take(12).forEach { r ->
                            Text("• ${r.widthMm}×${r.heightMm} mm (${SqmCalc.fmt3(r.areaSqm)} SQM) from ${r.fromSheetLabel}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (res.sheets.isNotEmpty()) {
                    GlassCard {
                        SectionTitle("Sheet preview")
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            res.sheets.take(12).forEachIndexed { i, _ ->
                                OutlinedButton(onClick = { selectedSheet = i }, Modifier.weight(1f)) { Text("S${i + 1}") }
                            }
                        }
                        val sheet = res.sheets.getOrNull(selectedSheet) ?: res.sheets.first()
                        Spacer(Modifier.height(8.dp))
                        SheetPreview(
                            stockW = sheet.stockWidthMm, stockH = sheet.stockHeightMm,
                            // Remnant sheets store parent-sheet coordinates for
                            // placed pieces; preview them in remnant-local space.
                            placed = if (sheet.isRemnant) sheet.placed.map {
                                it.copy(x = it.x - sheet.originX, y = it.y - sheet.originY)
                            } else sheet.placed,
                            freeRects = sheet.freeRects,
                            marginLeft = if (customMarginsOn) mLeft else null,
                        )
                        Text(
                            "Sheet ${sheet.index + 1} — ${sheet.stockLabel}${if (sheet.isRemnant) " (remnant)" else ""} · ${String.format("%.1f%%", sheet.utilization * 100)} utilised · ${sheet.placed.size} pieces",
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                        )
                        if (sheet.cutSteps.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Cut sequence (table order):", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            sheet.cutSteps.forEach { c ->
                                Text(
                                    "#${c.seq}  ${c.axis.name.lowercase().replaceFirstChar { it.titlecase() }} @ ${c.atMm}mm  (span ${c.fromMm}–${c.toMm}, stage ${c.stage})",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                GlassCard {
                    SectionTitle("Export optimization result")
                    Spacer(Modifier.height(8.dp))
                    val labels = resultPieces.mapIndexed { i, p -> i to "${p.label} ${p.widthMm}x${p.heightMm}" }.toMap()
                    ExportBar(
                        baseName = "CuttingPlan",
                        xlsx = {
                            XlsxIo.write(
                                listOf(
                                    XlsxIo.Sheet("Placements", optimizationRows(res, labels)),
                                    XlsxIo.Sheet("CutList", optimizationCutsRows(res)),
                                    XlsxIo.Sheet(
                                        "Summary",
                                        listOf(
                                            listOf("Item", "Value"),
                                            listOf("Sheets used", res.newSheets.size),
                                            listOf("Remnant sheets", res.remnantSheets.size),
                                            listOf("Utilisation %", String.format("%.2f", res.overallUtilization * 100)),
                                            listOf("Stock SQM", res.totalStockSqm),
                                            listOf("Waste SQM", res.wasteSqm),
                                            listOf("Unplaced pieces", res.unplacedCount),
                                            listOf("Goal", pattern.label()),
                                        ),
                                    ),
                                )
                            )
                        },
                        csv = { optimizationRows(res, labels) },
                        pdf = {
                            optimizationPdfBytes(
                                res,
                                "Stocks: " + resultStocksCost.keys.joinToString(", "),
                                "Goal: ${pattern.label()} · Rotation: $allowRotation · Split: $splitRule.name",
                                store.companyName,
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showInqPicker) {
        AlertDialog(
            onDismissRequest = { showInqPicker = false },
            title = { Text("Add pieces from inquiry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (store.inquiries.isEmpty()) Text("No inquiries saved yet.", style = MaterialTheme.typography.bodyMedium)
                    store.inquiries.forEach { inq ->
                        TextButton(onClick = { addInquiryPieces(inq.id) }) {
                            Text("${inq.number} — ${inq.customerName} (${inq.lines.count { it.isValid }} lines)")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInqPicker = false }) { Text("Cancel") } },
        )
    }
    if (showPiPicker) {
        AlertDialog(
            onDismissRequest = { showPiPicker = false },
            title = { Text("Add pieces from proforma") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (store.proformas.isEmpty()) Text("No proforma invoices saved yet.", style = MaterialTheme.typography.bodyMedium)
                    store.proformas.forEach { pi ->
                        TextButton(onClick = { addProformaPieces(pi.id) }) {
                            Text("${pi.number} — ${pi.customerName} (${pi.lines.count { it.isValid }} lines)")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPiPicker = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ResultKvRow(k: String, v: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, style = MaterialTheme.typography.bodyMedium)
        Text(v, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun StockRowEditor(stock: StockSheet, onChange: (StockSheet) -> Unit, onDelete: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var label by remember(stock.id) { mutableStateOf(stock.label) }
            OutlinedTextField(
                value = label,
                onValueChange = { label = it; onChange(stock.copy(label = it)) },
                label = { Text("Stock label") }, modifier = Modifier.weight(1f), singleLine = true,
            )
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete stock", tint = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IntField("Thick mm", stock.thicknessMm, { onChange(stock.copy(thicknessMm = it)) }, Modifier.weight(1f))
            IntField("W mm", stock.widthMm, { onChange(stock.copy(widthMm = it)) }, Modifier.weight(1f))
            IntField("H mm", stock.heightMm, { onChange(stock.copy(heightMm = it)) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            var color by remember(stock.id) { mutableStateOf(stock.color) }
            OutlinedTextField(
                value = color,
                onValueChange = { color = it; onChange(stock.copy(color = it)) },
                label = { Text("Colour") }, modifier = Modifier.weight(1f), singleLine = true,
            )
            IntField("Max sheets (0=∞)", stock.maxSheets, { onChange(stock.copy(maxSheets = it)) }, Modifier.weight(1f))
            DoubleField("Cost/sheet", stock.costPerSheet, { onChange(stock.copy(costPerSheet = it)) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PieceRowEditor(piece: PieceSpec, onChange: (PieceSpec) -> Unit, onDelete: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var label by remember(piece.id) { mutableStateOf(piece.label) }
            OutlinedTextField(
                value = label,
                onValueChange = { label = it; onChange(piece.copy(label = it)) },
                label = { Text("Piece label") }, modifier = Modifier.weight(1f), singleLine = true,
            )
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete piece", tint = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IntField("W mm", piece.widthMm, { onChange(piece.copy(widthMm = it)) }, Modifier.weight(1f))
            IntField("H mm", piece.heightMm, { onChange(piece.copy(heightMm = it)) }, Modifier.weight(1f))
            IntField("Qty", piece.qty, { onChange(piece.copy(qty = it)) }, Modifier.weight(0.8f))
            IntField("Thick", piece.thicknessMm, { onChange(piece.copy(thicknessMm = it)) }, Modifier.weight(0.8f))
        }
        Spacer(Modifier.height(6.dp))
        var color by remember(piece.id) { mutableStateOf(piece.color) }
        OutlinedTextField(
            value = color,
            onValueChange = { color = it; onChange(piece.copy(color = it)) },
            label = { Text("Colour (blank = auto-match stock)") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
        )
    }
}

private val PIECE_COLORS = listOf(
    Color(0xFF19B8A6), Color(0xFF2B7FA3), Color(0xFF7A4FA3), Color(0xFFE08A2E),
    Color(0xFFD94F70), Color(0xFF4CAF50), Color(0xFF1565C0), Color(0xFFEF6C00),
)

@Composable
private fun SheetPreview(
    stockW: Int,
    stockH: Int,
    placed: List<proglass.optimize.PlacedPiece>,
    freeRects: List<proglass.optimize.IntRect>,
    marginLeft: Int?,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wDp = maxWidth
        val ratio = if (stockW > 0) stockH.toFloat() / stockW else 0.68f
        val hDp = (wDp.value * ratio).coerceIn(120f, 340f).dp
        Canvas(Modifier.fillMaxWidth().height(hDp)) {
            val sx = size.width / stockW.coerceAtLeast(1)
            val sy = size.height / stockH.coerceAtLeast(1)
            val scale = minOf(sx, sy)
            // stock background
            drawRect(
                color = Color(0xFFEAF1F6),
                topLeft = Offset(0f, 0f),
                size = Size(stockW * scale, stockH * scale),
            )
            // free rectangles (waste / remnants)
            freeRects.forEach { r ->
                drawRect(
                    color = Color(0x22000000),
                    topLeft = Offset(r.x * scale, r.y * scale),
                    size = Size(r.w * scale, r.h * scale),
                    style = Stroke(width = 1.5f),
                )
            }
            // placed pieces
            placed.forEach { p ->
                val color = PIECE_COLORS[p.pieceIndex.mod(PIECE_COLORS.size)]
                drawRect(
                    color = color.copy(alpha = 0.78f),
                    topLeft = Offset(p.x * scale, p.y * scale),
                    size = Size(p.widthMm * scale, p.heightMm * scale),
                )
                drawRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(p.x * scale, p.y * scale),
                    size = Size(p.widthMm * scale, p.heightMm * scale),
                    style = Stroke(width = 2f),
                )
            }
            // outer border
            drawRect(
                color = Color(0xFF0B2239),
                topLeft = Offset(0f, 0f),
                size = Size(stockW * scale, stockH * scale),
                style = Stroke(width = 3f),
            )
        }
    }
}
