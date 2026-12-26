package com.jubersaleem.proglass.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import com.jubersaleem.proglass.core.CsvIo
import com.jubersaleem.proglass.core.LineCalc
import com.jubersaleem.proglass.core.PricingCalc
import com.jubersaleem.proglass.core.SqmCalc
import com.jubersaleem.proglass.core.XlsxIo
import com.jubersaleem.proglass.core.copyToUri
import com.jubersaleem.proglass.core.exportFile
import com.jubersaleem.proglass.core.shareFile
import com.jubersaleem.proglass.model.GlassLine
import com.jubersaleem.proglass.model.PricingSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(14.dp)) { content() }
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
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(12.dp),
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
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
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
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        enabled = enabled,
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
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
 * One Step 5 / inquiry line editor. SQM and Total SQM are always derived
 * live (never typed), for both modules — and therefore also for imports.
 */
@Composable
fun LineItemEditor(
    line: GlassLine,
    section: PricingSection? = null,
    currency: String = "AED",
    onChange: (GlassLine) -> Unit,
    onDelete: () -> Unit,
) {
    val perimeter = section?.perimeterFactor ?: 2
    val m = LineCalc.metrics(line, perimeter)
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var refText by remember(line.id) { mutableStateOf(line.glassRef) }
            OutlinedTextField(
                value = refText,
                onValueChange = { refText = it; onChange(line.copy(glassRef = it)) },
                label = { Text("Glass Ref", maxLines = 1) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
            )
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete line", tint = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IntField("W1", line.w1, { onChange(line.copy(w1 = it)) }, Modifier.weight(1f))
            IntField("H1", line.h1, { onChange(line.copy(h1 = it)) }, Modifier.weight(1f))
            IntField("W2", line.w2, { onChange(line.copy(w2 = it)) }, Modifier.weight(1f))
            IntField("H2", line.h2, { onChange(line.copy(h2 = it)) }, Modifier.weight(1f))
            IntField("Qty", line.qty, { onChange(line.copy(qty = it)) }, Modifier.weight(0.85f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SQM ${SqmCalc.fmt3(m.sqm1)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text("Total ${SqmCalc.fmt3(m.totalSqm)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            if (m.sqm2 > 0) Text("SQM2 ${SqmCalc.fmt3(m.sqm2)} · Tot ${SqmCalc.fmt3(m.totalSqm2)}", style = MaterialTheme.typography.bodySmall)
            Text("LM ${SqmCalc.fmt3(m.lm1 + m.lm2)}", style = MaterialTheme.typography.bodySmall)
        }
        if (section != null) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DoubleField(
                    "Rate /sqm",
                    line.rateOverride ?: PricingCalc.effectiveRate(line, section),
                    { v -> onChange(line.copy(rateOverride = v)) },
                    Modifier.weight(1f),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Value ${com.jubersaleem.proglass.core.Money.fmt(PricingCalc.lineValue(line, section), currency)}",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        if (line.rateOverride != null) "Manual rate" else "Group auto rate (tap rate to override)",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (line.rateOverride != null) {
                    TextButton(onClick = { onChange(line.copy(rateOverride = null)) }) { Text("Auto") }
                }
            }
        }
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
