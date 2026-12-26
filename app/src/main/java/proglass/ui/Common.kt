package proglass.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import proglass.core.CsvIo
import proglass.core.LineCalc
import proglass.core.ManualPricing
import proglass.core.SqmCalc
import proglass.core.XlsxIo
import proglass.core.copyToUri
import proglass.core.exportFile
import proglass.core.shareFile
import proglass.model.GlassLine
import proglass.model.SpecSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Claymorphism card: a soft inflated piece floating on the board —
 * big radius, deep soft shadow, matte vertical gradient and a bright
 * top-left highlight wash. Compact 10dp padding for mobile density.
 */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val shape = RoundedCornerShape(24.dp)
    val shadowTint = if (dark) Color.Black.copy(alpha = 0.5f) else Brand.ClayShadow.copy(alpha = 0.5f)
    Box(
        modifier
            .fillMaxWidth()
            .shadow(elevation = 10.dp, shape = shape, ambientColor = shadowTint, spotColor = shadowTint)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(scheme.surface, scheme.surfaceVariant)))
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape),
    ) {
        // Clay top-left highlight wash (drawn under the content).
        Box(
            Modifier.matchParentSize().background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.35f), Color.Transparent),
                ),
            ),
        )
        Column(Modifier.padding(10.dp)) { content() }
    }
}

/** Inset "pressed clay" well colours shared by every text field. */
@Composable
fun clayFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/**
 * Saved-company picker: horizontally scrolling clay chips (None + every
 * saved company). Selecting a company fills the document's customer
 * fields at the call site.
 */
@Composable
fun CompanyPickerRow(
    companies: List<proglass.model.Company>,
    selectedId: String,
    onSelect: (proglass.model.Company?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Company (saved)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = selectedId.isBlank(),
                onClick = { onSelect(null) },
                label = { Text("None", maxLines = 1) },
                shape = RoundedCornerShape(12.dp),
            )
            companies.forEach { c ->
                FilterChip(
                    selected = c.id == selectedId,
                    onClick = { onSelect(c) },
                    label = { Text(c.name.ifBlank { "Company" }, maxLines = 1) },
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
        if (companies.isEmpty()) {
            Text(
                "No saved companies yet — add suppliers/customers from the Companies page.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun ProField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, maxLines = 1) },
        modifier = modifier.fillMaxWidth().heightIn(min = 50.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(14.dp),
        colors = clayFieldColors(),
    )
}

/** Integer field that keeps its own text while the model value updates. */
@Composable
fun IntField(label: String, value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(label) { mutableStateOf(if (value == 0) "" else value.toString()) }
    // Re-sync only when the model changes externally (import / duplicate);
    // while typing, the parsed text always equals the model value.
    androidx.compose.runtime.LaunchedEffect(value) {
        if ((text.toIntOrNull() ?: 0) != value) text = if (value == 0) "" else value.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() }.take(7)
            onValue(text.toIntOrNull() ?: 0)
        },
        label = { Text(label, maxLines = 1) },
        modifier = modifier.heightIn(min = 48.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = clayFieldColors(),
    )
}

/** Decimal field (rates, dimensions factors) with internal text state. */
@Composable
fun DoubleField(label: String, value: Double, onValue: (Double) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var text by remember(label) { mutableStateOf(formatDouble(value)) }
    androidx.compose.runtime.LaunchedEffect(value) {
        if ((text.toDoubleOrNull() ?: 0.0) != value) text = formatDouble(value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() || it == '.' }
            onValue(text.toDoubleOrNull() ?: 0.0)
        },
        label = { Text(label, maxLines = 1) },
        modifier = modifier.heightIn(min = 48.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        enabled = enabled,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = clayFieldColors(),
    )
}

private fun formatDouble(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

@Composable
fun ChipSelectRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Wrap manually in chunks of 3 for small screens.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.chunked(3).forEach { chunk ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chunk.forEach { opt ->
                        val isSel = opt == selected
                        SuggestionChip(
                            onClick = { onSelect(opt) },
                            label = { Text(opt) },
                            colors = if (isSel) SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                labelColor = MaterialTheme.colorScheme.onPrimary,
                            ) else SuggestionChipDefaults.suggestionChipColors(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusChip(status: String) {
    val color = when (status) {
        "Confirmed", "Approved" -> Color(0xFF1B7A43)
        "Cancelled", "Rejected" -> Color(0xFFB3261E)
        "Hold", "Expired" -> Color(0xFF9A6B00)
        "Sent" -> Brand.TealDark
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        Modifier.background(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(50),
        ).padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(status, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, confirmLabel: String = "Delete", onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Gradient hero banner used on Home / editor headers. */
@Composable
fun HeroBanner(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().background(
            brush = Brush.linearGradient(listOf(Brand.Navy, Brand.NavyLight, Brand.TealDark)),
            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
        ).padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Brand.GlassLight)
        }
    }
}

/**
 * One Step 5 / inquiry line editor — a single compact row mirroring the
 * document table:
 *   GlassRef | W1 H1 W2 H2 | Qty | SQM | Total SQM | Price | Total Price
 * (proforma only: Price + Total Price; inquiry stops at Total SQM).
 * SQM / Total SQM are always derived live (never typed), for both
 * modules — and therefore also for imports. Price is manually entered.
 */
@Composable
fun LineItemEditor(
    line: GlassLine,
    showPrice: Boolean = false,
    currency: String = "AED",
    onChange: (GlassLine) -> Unit,
    onDelete: () -> Unit,
) {
    val m = LineCalc.metrics(line, 2)
    GlassCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            var refText by remember(line.id) { mutableStateOf(line.glassRef) }
            OutlinedTextField(
                value = refText,
                onValueChange = { refText = it; onChange(line.copy(glassRef = it)) },
                label = { Text("Glass Ref", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1.15f).heightIn(min = 48.dp),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = clayFieldColors(),
            )
            IntField("W1", line.w1, { onChange(line.copy(w1 = it)) }, Modifier.weight(0.62f))
            IntField("H1", line.h1, { onChange(line.copy(h1 = it)) }, Modifier.weight(0.62f))
            IntField("W2", line.w2, { onChange(line.copy(w2 = it)) }, Modifier.weight(0.62f))
            IntField("H2", line.h2, { onChange(line.copy(h2 = it)) }, Modifier.weight(0.62f))
            IntField("Qty", line.qty, { onChange(line.copy(qty = it)) }, Modifier.weight(0.55f))
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KvText("SQM", SqmCalc.fmt3(m.sqm1))
            KvText("Total SQM", SqmCalc.fmt3(m.totalSqm))
            if (showPrice) {
                Spacer(Modifier.weight(1f))
                DoubleField(
                    "Price /SQM ($currency)",
                    line.price,
                    { v -> onChange(line.copy(price = v)) },
                    Modifier.width(118.dp),
                )
                Text(
                    "Total ${proglass.core.Money.fmt(ManualPricing.lineValue(line), currency)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun KvText(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Export bar: Excel / CSV / PDF share buttons, plus "Save to device"
 * through the system file picker (SAF) — no storage permission required.
 */
@Composable
fun ExportBar(
    baseName: String,
    xlsx: () -> ByteArray,
    csv: () -> List<List<Any?>>,
    pdf: () -> ByteArray,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val bytes = pendingBytes
        if (uri != null && bytes != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        true
                    }.getOrDefault(false)
                }
                message = if (ok) "Saved $pendingName" else "Could not save the file."
            }
        }
    }

    fun share(name: String, mime: String, produce: () -> ByteArray) {
        scope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { exportFile(context, name, produce) }.getOrNull() }
            if (file != null) shareFile(context, file, mime) else message = "Export failed — please try again."
        }
    }

    fun saveAs(name: String, produce: () -> ByteArray) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { produce() }.getOrNull() }
            if (bytes == null) { message = "Export failed — please try again."; return@launch }
            pendingBytes = bytes
            pendingName = name
            saveLauncher.launch(name)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { share("$baseName.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx) }, Modifier.weight(1f)) { Text("Excel") }
            Button(onClick = { share("$baseName.csv", "text/csv", { CsvIo.write(csv()).toByteArray(Charsets.UTF_8) }) }, Modifier.weight(1f)) { Text("CSV") }
            Button(onClick = { share("$baseName.pdf", "application/pdf", pdf) }, Modifier.weight(1f)) { Text("PDF") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { saveAs("$baseName.xlsx", xlsx) }, Modifier.weight(1f)) { Text("Save Excel") }
            OutlinedButton(onClick = { saveAs("$baseName.csv", { CsvIo.write(csv()).toByteArray(Charsets.UTF_8) }) }, Modifier.weight(1f)) { Text("Save CSV") }
            OutlinedButton(onClick = { saveAs("$baseName.pdf", pdf) }, Modifier.weight(1f)) { Text("Save PDF") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/**
 * Import button (SAF picker). Reads .xlsx (zip) or .csv, returns string
 * rows to the caller, which maps GlassRef/W1/H1/W2/H2/Qty only.
 */
@Composable
fun ImportButton(label: String, onRows: (List<List<String>>, String) -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching null
                    val isZip = bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
                    val rows = if (isZip) XlsxIo.readFirstSheet(bytes)
                    else CsvIo.parse(bytes.toString(Charsets.UTF_8))
                    rows to (if (isZip) "Excel" else "CSV")
                }.getOrNull()
            }
            if (result == null) onMessage("Could not read that file. Use a valid .xlsx or .csv export.")
            else onRows(result.first, result.second)
        }
    }
    OutlinedButton(onClick = {
        launcher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/*", "application/*"))
    }) { Text(label) }
}

@Composable
fun AddLineButton(label: String, onAdd: () -> Unit) {
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
fun DuplicateButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate") }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
