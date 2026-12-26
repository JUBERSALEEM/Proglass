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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

// ── Theme-aware surfaces ────────────────────────────────────────────────────
// Two separate looks, never mixed: Business (flat Card) vs Clay (inflated
// clay piece). GlassCard / field colours branch on LocalClayMode.

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (!LocalClayMode.current) {
        // BUSINESS: flat professional card.
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.55f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(Modifier.padding(12.dp)) { content() }
        }
        return
    }
    // CLAY: soft inflated piece on the board.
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

/** Field colours per theme: clay inset well (Clay) vs flat surface (Business). */
@Composable
fun clayFieldColors() = if (!LocalClayMode.current) {
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        disabledContainerColor = MaterialTheme.colorScheme.surface,
        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        disabledBorderColor = MaterialTheme.colorScheme.outline,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledTextColor = MaterialTheme.colorScheme.onSurface,
        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
} else {
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledTextColor = MaterialTheme.colorScheme.onSurface,
        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Compact dropdown field (thickness / colour / spacer / currency …). */
@Composable
fun ClayDropdown(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.heightIn(min = 48.dp).clickable { expanded = true }) {
        OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true, enabled = false,
            label = { Text(label, maxLines = 1) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = clayFieldColors(),
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, "Select") },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = { onSelect(opt); expanded = false },
                )
            }
        }
    }
}

/** Currency picker over [proglass.model.Currencies] (INR ₹, USD $, EUR €, AED …). */
@Composable
fun CurrencyPicker(
    label: String,
    code: String,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    val options = proglass.model.Currencies.ALL.map { it.label }
    ClayDropdown(
        label = label,
        value = proglass.model.Currencies.label(code),
        options = options,
        onSelect = { sel -> onSelect(proglass.model.Currencies.normalize(sel.substringBefore(" "))) },
        modifier = modifier,
    )
}

/** Circular initials avatar used by the stylish document lists. */
@Composable
fun InitialsAvatar(name: String, tint: Color = MaterialTheme.colorScheme.primary) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "?" }
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, fontWeight = FontWeight.Bold, color = tint, style = MaterialTheme.typography.bodyMedium)
    }
}

// ── Shared Step-4 spec editor (used by Proforma Step 4 AND Inquiry specs) ───

@Composable
private fun PaneDropdowns(
    label: String,
    thicknessMm: Int,
    color: String,
    finish: String,
    onChange: (Int, String, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ClayDropdown(
                label = "Thickness",
                value = "${thicknessMm}mm",
                options = proglass.model.GlassCatalog.THICKNESSES.map { "${it}mm" },
                onSelect = { onChange(it.removeSuffix("mm").toIntOrNull() ?: thicknessMm, color, finish) },
                modifier = Modifier.weight(0.85f),
            )
            ClayDropdown(
                label = "Colour",
                value = color,
                options = proglass.model.GlassCatalog.COLORS,
                onSelect = { onChange(thicknessMm, it, finish) },
                modifier = Modifier.weight(1.1f),
            )
            ClayDropdown(
                label = "Finish",
                value = finish.ifBlank { "None" },
                options = proglass.model.GlassCatalog.FINISHES,
                onSelect = { onChange(thicknessMm, color, if (it == "None") "" else it) },
                modifier = Modifier.weight(0.75f),
            )
        }
    }
}

@Composable
private fun SpacerDropdowns(sec: proglass.model.SpecSection, onChange: (proglass.model.SpecSection) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Spacer", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ClayDropdown(
                label = "Spacer size",
                value = "${sec.spacerSizeMm}mm",
                options = proglass.model.GlassCatalog.SPACER_SIZES.map { "${it}mm" },
                onSelect = { onChange(sec.copy(spacerSizeMm = it.removeSuffix("mm").toIntOrNull() ?: sec.spacerSizeMm)) },
                modifier = Modifier.weight(1f),
            )
            ClayDropdown(
                label = "Spacer type",
                value = proglass.model.GlassCatalog.SPACER_TYPE_OPTIONS
                    .firstOrNull { it.second == sec.spacerType }?.first ?: sec.spacerType,
                options = proglass.model.GlassCatalog.SPACER_TYPE_OPTIONS.map { it.first },
                onSelect = { sel ->
                    val stored = proglass.model.GlassCatalog.SPACER_TYPE_OPTIONS
                        .firstOrNull { it.first == sel }?.second ?: "Normal"
                    onChange(sec.copy(spacerType = stored))
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The full Step 4 spec generator: glass type, separate thickness/colour/
 * finish dropdowns per pane, a separate spacer section (size + type) and
 * interlayer dropdown. Shared verbatim by Proforma Step 4 and Inquiry specs.
 */
@Composable
fun SpecBuildEditor(
    sec: proglass.model.SpecSection,
    onChange: (proglass.model.SpecSection) -> Unit,
    showPerimeter: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Glass type", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        ChipSelectRow(proglass.model.GlassTypes.ALL, sec.glassType) { onChange(sec.copy(glassType = it)) }

        PaneDropdowns("Outer pane", sec.pane1ThicknessMm, sec.pane1Color, sec.pane1Finish) { th, col, fin ->
            onChange(sec.copy(pane1ThicknessMm = th, pane1Color = col, pane1Finish = fin))
        }
        when (sec.glassType) {
            proglass.model.GlassTypes.DGU -> {
                SpacerDropdowns(sec, onChange)
                PaneDropdowns("Inner pane", sec.pane2ThicknessMm, sec.pane2Color, sec.pane2Finish) { th, col, fin ->
                    onChange(sec.copy(pane2ThicknessMm = th, pane2Color = col, pane2Finish = fin))
                }
            }
            proglass.model.GlassTypes.LAM -> {
                PaneDropdowns("Inner pane", sec.pane2ThicknessMm, sec.pane2Color, sec.pane2Finish) { th, col, fin ->
                    onChange(sec.copy(pane2ThicknessMm = th, pane2Color = col, pane2Finish = fin))
                }
                ClayDropdown(
                    label = "Interlayer",
                    value = sec.interlayerType,
                    options = proglass.model.GlassCatalog.INTERLAYERS,
                    onSelect = { onChange(sec.copy(interlayerType = it)) },
                )
            }
            proglass.model.GlassTypes.DGU_LAM -> {
                SpacerDropdowns(sec, onChange)
                PaneDropdowns("Laminated panes", sec.pane2ThicknessMm, sec.pane2Color, sec.pane2Finish) { th, col, fin ->
                    onChange(sec.copy(pane2ThicknessMm = th, pane2Color = col, pane2Finish = fin))
                }
                ClayDropdown(
                    label = "Interlayer",
                    value = sec.interlayerType,
                    options = proglass.model.GlassCatalog.INTERLAYERS,
                    onSelect = { onChange(sec.copy(interlayerType = it)) },
                )
            }
        }
        ProField(
            "Spec label override (optional — blank = generated)",
            sec.specLabel, { onChange(sec.copy(specLabel = it)) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Generated specification:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(
                sec.displaySpecLabel.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (showPerimeter) {
            IntField(
                "Perimeter factor (LM — Step 6 linear-metre charges)",
                sec.perimeterFactor, { onChange(sec.copy(perimeterFactor = it.coerceAtLeast(1))) },
            )
        }
    }
}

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
    val (bg, fg) = when (status.lowercase()) {
        "approved", "confirmed", "delivered" -> Color(0xFFD9F2E8) to Color(0xFF047857)
        "sent" -> Color(0xFFDCE9F7) to Color(0xFF0B2239)
        "received", "prepared" -> Color(0xFFD3F0EB) to Color(0xFF0E8A7B)
        "cancelled", "rejected" -> Color(0xFFFBE3E0) to Color(0xFFB3261E)
        "hold", "expired" -> Color(0xFFFFF1CF) to Color(0xFF9A6B00)
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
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
