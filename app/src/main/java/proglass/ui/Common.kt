package proglass.ui
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.unit.sp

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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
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
import proglass.core.InputSafety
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
            // Thickness: pick from the catalogue or type any size (mm).
            EditableDropdown(
                label = "Thickness (mm)",
                value = thicknessMm.toString(),
                options = proglass.model.GlassCatalog.THICKNESSES.map { it.toString() },
                onValueChange = { txt ->
                    txt.filter { it.isDigit() }.toIntOrNull()?.let { onChange(it, color, finish) }
                },
                modifier = Modifier.weight(0.85f),
            )
            // Colour: pick from the catalogue or type any colour.
            EditableDropdown(
                label = "Colour",
                value = color,
                options = proglass.model.GlassCatalog.COLORS,
                onValueChange = { onChange(thicknessMm, it, finish) },
                modifier = Modifier.weight(1.1f),
            )
            // Finish: Annealed / Heat Strengthened (Half Temper) / FT / Heat Soak / None.
            EditableDropdown(
                label = "Finish",
                value = proglass.model.GlassCatalog.FINISH_OPTIONS
                    .firstOrNull { it.second == finish }?.first ?: finish.ifBlank { "None" },
                options = proglass.model.GlassCatalog.FINISH_OPTIONS.map { it.first },
                onValueChange = { txt ->
                    val stored = proglass.model.GlassCatalog.FINISH_OPTIONS
                        .firstOrNull { it.first == txt }?.second ?: txt.trim()
                    onChange(thicknessMm, color, stored)
                },
                modifier = Modifier.weight(0.85f),
            )
        }
    }
}

@Composable
private fun SpacerDropdowns(sec: proglass.model.SpecSection, onChange: (proglass.model.SpecSection) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Spacer", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EditableDropdown(
                label = "Spacer size (mm)",
                value = sec.spacerSizeMm.toString(),
                options = proglass.model.GlassCatalog.SPACER_SIZES.map { it.toString() },
                onValueChange = { txt ->
                    txt.filter { it.isDigit() }.toIntOrNull()?.let { onChange(sec.copy(spacerSizeMm = it)) }
                },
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
        if ((InputSafety.parseFiniteDouble(text) ?: 0.0) != value) text = formatDouble(value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            // DA-17: reject over-long/multi-dot input wholesale and never let
            // a non-finite parse (e.g. 400 digits → Infinity) into the model.
            val filtered = raw.filter { it.isDigit() || it == '.' }
            if (InputSafety.isAcceptableDecimalText(filtered)) {
                text = filtered
                onValue(InputSafety.parseFiniteDouble(text) ?: 0.0)
            }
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

private fun formatDouble(v: Double): String = when {
    !v.isFinite() -> "0"
    v == v.toLong().toDouble() -> v.toLong().toString()
    else -> v.toString()
}

@Composable
fun ChipSelectRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    // Single scrollable row — statuses (Received, Prepared, Sent …) stay
    // on ONE row, centred spacing, compact for mobile.
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { opt ->
            val isSel = opt == selected
            SuggestionChip(
                onClick = { onSelect(opt) },
                label = { Text(opt, maxLines = 1) },
                shape = RoundedCornerShape(12.dp),
                colors = if (isSel) SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    labelColor = MaterialTheme.colorScheme.onPrimary,
                ) else SuggestionChipDefaults.suggestionChipColors(),
            )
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

    // Popup-menu export: one button opens a professional dropdown list
    // (share / save as × Excel / CSV / PDF) instead of six inline buttons.
    var menuOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Button(
                onClick = { menuOpen = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export / Share", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Open export menu")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                fun pick(block: () -> Unit) { menuOpen = false; block() }
                DropdownMenuItem(
                    text = { Text("Share Excel (.xlsx)") },
                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                    onClick = { pick { share("$baseName.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx) } },
                )
                DropdownMenuItem(
                    text = { Text("Share CSV") },
                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                    onClick = { pick { share("$baseName.csv", "text/csv", { CsvIo.write(csv()).toByteArray(Charsets.UTF_8) }) } },
                )
                DropdownMenuItem(
                    text = { Text("Share PDF") },
                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                    onClick = { pick { share("$baseName.pdf", "application/pdf", pdf) } },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Save Excel (.xlsx)…") },
                    leadingIcon = { Icon(Icons.Filled.Save, null) },
                    onClick = { pick { saveAs("$baseName.xlsx", xlsx) } },
                )
                DropdownMenuItem(
                    text = { Text("Save CSV…") },
                    leadingIcon = { Icon(Icons.Filled.Save, null) },
                    onClick = { pick { saveAs("$baseName.csv", { CsvIo.write(csv()).toByteArray(Charsets.UTF_8) }) } },
                )
                DropdownMenuItem(
                    text = { Text("Save PDF…") },
                    leadingIcon = { Icon(Icons.Filled.Save, null) },
                    onClick = { pick { saveAs("$baseName.pdf", pdf) } },
                )
            }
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

// ── Glass-line entry table (screenshot-style grid) ──────────────────────────
// Dark header row, borderless editable cells, horizontally scrollable
// calculated columns (SQM1/SQM2/LM1/LM2 via the Pane selector dropdown),
// zebra rows and a red ✕ delete at the far right — maximum rows visible.

@Composable
private fun CellTextField(
    value: String,
    numeric: Boolean,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Center,
    decimal: Boolean = false,
) {
    var text by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    // Resync when the model changes externally (import / add-rows / duplicate).
    androidx.compose.runtime.LaunchedEffect(value) {
        if (decimal) {
            val parsed = text.toDoubleOrNull() ?: 0.0
            val model = value.toDoubleOrNull() ?: 0.0
            if (parsed != model) text = value
        } else if (numeric) {
            val parsed = text.toIntOrNull() ?: 0
            val model = value.toIntOrNull() ?: 0
            if (parsed != model) text = value
        } else if (text != value) {
            text = value
        }
    }
    Box(
        modifier
            .height(42.dp)
            .border(0.dp, Color.Transparent)
            .background(Color.Transparent)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = text,
            onValueChange = { raw ->
                val filtered = when {
                    decimal -> raw.filter { it.isDigit() || it == '.' }.take(10)
                    numeric -> raw.filter { it.isDigit() }.take(7)
                    else -> raw
                }
                // Reject a second decimal point instead of desyncing text/model (DA-17).
                if (!decimal || filtered.count { it == '.' } <= 1) {
                    text = filtered
                    onValue(filtered)
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                textAlign = align,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
                color = if (color == Color.Unspecified) scheme.onSurface else color,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().height(42.dp)
                        .border(
                            width = if (focused) 1.5.dp else 1.dp,
                            color = if (focused) scheme.primary.copy(alpha = 0.7f) else scheme.outlineVariant.copy(alpha = 0.32f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .background(scheme.surface.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp),
                    contentAlignment = if (align == TextAlign.Start) Alignment.CenterStart else Alignment.Center,
                ) { inner() }
            },
        )
    }
}

@Composable
private fun CellReadOnly(text: String, bold: Boolean = false, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    Box(modifier.height(42.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun CellHeader(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 9.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        textAlign = align,
        maxLines = 1,
    )
}

private val GLASS_REF_W = 104
private val DIM_W = 54
private val QTY_W = 46
private val CALC_W = 76
private val PRICE_W = 82
private val TOTAL_W = 92
private val DEL_W = 38

/**
 * Scrollable glass entry grid for one specification.
 * [indexedLines] pairs each line with its index in the owner's full list.
 * The Pane dropdown switches the calculated columns: SQM1/LM1 (W1×H1),
 * SQM2/LM2 (W2×H2) or all of them.
 */
@Composable
fun GlassLineTable(
    indexedLines: List<Pair<Int, GlassLine>>,
    showPrice: Boolean,
    currency: String,
    perimeterFactor: Int,
    onLineChange: (Int, GlassLine) -> Unit,
    onDelete: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0 = SQM columns (SQM, TOTAL SQM, SQM2, TOTAL SQM2) · 1 = LM columns (LM1, LM2).
    // Switched by the dropdown in the calc column header itself.
    var metricMode by remember { mutableStateOf(0) }
    var headerMenuOpen by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val scheme = MaterialTheme.colorScheme
    val calcColumns: List<String> = if (metricMode == 1) {
        listOf("LM1", "LM2")
    } else {
        listOf("SQM", "TOTAL SQM", "SQM2", "TOTAL SQM2")
    }
    val totalWidthDp = GLASS_REF_W + DIM_W * 4 + QTY_W + CALC_W * calcColumns.size +
        (if (showPrice) PRICE_W + TOTAL_W else 0) + DEL_W

    Column(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(14.dp)),
        ) {
            Box(Modifier.horizontalScroll(scrollState)) {
                Column(Modifier.width(totalWidthDp.dp)) {
                    // Header — first calc header carries the SQM/LM dropdown.
                    Row(Modifier.fillMaxWidth().background(scheme.primary)) {
                        CellHeader("GLASS REF", Modifier.width(GLASS_REF_W.dp), TextAlign.Start)
                        CellHeader("W1", Modifier.width(DIM_W.dp))
                        CellHeader("H1", Modifier.width(DIM_W.dp))
                        CellHeader("W2", Modifier.width(DIM_W.dp))
                        CellHeader("H2", Modifier.width(DIM_W.dp))
                        CellHeader("QTY", Modifier.width(QTY_W.dp))
                        // Column-header dropdown: SQM ⇄ LM
                        Box(Modifier.width(CALC_W.dp)) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { headerMenuOpen = true }
                                    .padding(horizontal = 4.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    calcColumns.first(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                                Icon(
                                    Icons.Filled.ArrowDropDown,
                                    contentDescription = "Switch calculated columns SQM or LM",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = headerMenuOpen,
                                onDismissRequest = { headerMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("SQM — area columns") },
                                    trailingIcon = if (metricMode == 0) {
                                        { Icon(Icons.Filled.Check, contentDescription = "Selected") }
                                    } else null,
                                    onClick = { metricMode = 0; headerMenuOpen = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("LM — linear metres") },
                                    trailingIcon = if (metricMode == 1) {
                                        { Icon(Icons.Filled.Check, contentDescription = "Selected") }
                                    } else null,
                                    onClick = { metricMode = 1; headerMenuOpen = false },
                                )
                            }
                        }
                        calcColumns.drop(1).forEach { c -> CellHeader(c, Modifier.width(CALC_W.dp)) }
                        if (showPrice) {
                            CellHeader("PRICE", Modifier.width(PRICE_W.dp))
                            CellHeader("TOTAL", Modifier.width(TOTAL_W.dp))
                        }
                        CellHeader("", Modifier.width(DEL_W.dp))
                    }
                    if (indexedLines.isEmpty()) {
                        Text(
                            "No glass lines yet — tap “+ Add Glass Line”.",
                            Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                        )
                    }
                    indexedLines.forEachIndexed { rowIdx, (globalIdx, line) ->
                        // key() + stable row params: editing one row recomposes
                        // only that row, keeping long tables smooth.
                        key(globalIdx) {
                            GlassEntryRow(
                                line = line,
                                globalIdx = globalIdx,
                                metricMode = metricMode,
                                showPrice = showPrice,
                                perimeterFactor = perimeterFactor,
                                shaded = rowIdx % 2 == 1,
                                onLineChange = onLineChange,
                                onDelete = onDelete,
                            )
                        }
                        if (rowIdx < indexedLines.lastIndex) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant.copy(alpha = 0.45f)))
                        }
                    }
                }
            }
        }
    }
}

/** One glass entry row. Extracted so Compose can skip unchanged rows. */
@Composable
private fun GlassEntryRow(
    line: GlassLine,
    globalIdx: Int,
    metricMode: Int,
    showPrice: Boolean,
    perimeterFactor: Int,
    shaded: Boolean,
    onLineChange: (Int, GlassLine) -> Unit,
    onDelete: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val latestChange by rememberUpdatedState(onLineChange)
    val m = proglass.core.LineCalc.metrics(line, perimeterFactor)
    val calcValues: List<Pair<String, Boolean>> = if (metricMode == 1) {
        listOf(
            proglass.core.SqmCalc.fmt3(m.lm1) to false,
            proglass.core.SqmCalc.fmt3(m.lm2) to false,
        )
    } else {
        listOf(
            proglass.core.SqmCalc.fmt3(m.sqm1) to false,
            proglass.core.SqmCalc.fmt3(m.totalSqm) to true,
            proglass.core.SqmCalc.fmt3(m.sqm2) to false,
            proglass.core.SqmCalc.fmt3(m.totalSqm2) to true,
        )
    }
    Row(
        Modifier.fillMaxWidth()
            .background(if (shaded) scheme.surfaceVariant.copy(alpha = 0.45f) else Color.Transparent)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CellTextField(
            value = line.glassRef, numeric = false,
            onValue = { latestChange(globalIdx, line.copy(glassRef = it)) },
            modifier = Modifier.width(GLASS_REF_W.dp), align = TextAlign.Start,
        )
        // Dimension fields stay EMPTY (not 0) until typed.
        CellTextField(
            value = if (line.w1 == 0) "" else line.w1.toString(), numeric = true,
            onValue = { latestChange(globalIdx, line.copy(w1 = it.toIntOrNull() ?: 0)) },
            modifier = Modifier.width(DIM_W.dp),
        )
        CellTextField(
            value = if (line.h1 == 0) "" else line.h1.toString(), numeric = true,
            onValue = { latestChange(globalIdx, line.copy(h1 = it.toIntOrNull() ?: 0)) },
            modifier = Modifier.width(DIM_W.dp),
        )
        CellTextField(
            value = if (line.w2 == 0) "" else line.w2.toString(), numeric = true,
            onValue = { latestChange(globalIdx, line.copy(w2 = it.toIntOrNull() ?: 0)) },
            modifier = Modifier.width(DIM_W.dp),
        )
        CellTextField(
            value = if (line.h2 == 0) "" else line.h2.toString(), numeric = true,
            onValue = { latestChange(globalIdx, line.copy(h2 = it.toIntOrNull() ?: 0)) },
            modifier = Modifier.width(DIM_W.dp),
        )
        CellTextField(
            value = if (line.qty == 0) "" else line.qty.toString(), numeric = true,
            onValue = { latestChange(globalIdx, line.copy(qty = it.toIntOrNull() ?: 0)) },
            modifier = Modifier.width(QTY_W.dp), bold = true, color = scheme.secondary,
        )
        calcValues.forEach { (v, b) ->
            CellReadOnly(v, bold = b, modifier = Modifier.width(CALC_W.dp))
        }
        if (showPrice) {
            CellTextField(
                value = if (line.price == 0.0) "" else formatDouble(line.price),
                numeric = true,
                decimal = true,
                onValue = { latestChange(globalIdx, line.copy(price = it.toDoubleOrNull() ?: 0.0)) },
                modifier = Modifier.width(PRICE_W.dp),
            )
            CellReadOnly(
                proglass.core.num(proglass.core.ManualPricing.lineValue(line)),
                bold = true, modifier = Modifier.width(TOTAL_W.dp),
            )
        }
        IconButton(
            onClick = { onDelete(globalIdx) },
            modifier = Modifier.width(DEL_W.dp).height(42.dp),
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Delete row", tint = scheme.error, modifier = Modifier.size(17.dp))
        }
    }
}

/** Dark stats bar (LINES · QTY · SQM P1 · SQM P2 · LM …) under an entry table. */
@Composable
fun DocStatsBar(stats: List<Pair<String, String>>, accentIndex: Int = 2) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stats.forEachIndexed { i, (label, value) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, maxLines = 1)
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (i == accentIndex) Color(0xFF37E0C8) else Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/** "+ Add Glass Line" pill + "+N rows" chip opening a count dialog
 *  (type e.g. 25 → OK adds 25 empty rows under that specification). */
@Composable
fun AddGlassLineControls(
    lineCount: Int,
    onAddOne: () -> Unit,
    onAddMany: (Int) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onAddOne,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.height(42.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add Glass Line", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = { showDialog = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(42.dp),
        ) { Text("+N rows") }
        Spacer(Modifier.weight(1f))
        Text(
            "$lineCount ${if (lineCount == 1) "line" else "lines"} · Auto SQM/LM",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showDialog) {
        AddRowsDialog(title = "Add glass rows", onDismiss = { showDialog = false }) { n ->
            showDialog = false
            onAddMany(n)
        }
    }
}

/** Count prompt: type a number (e.g. 25), press OK → that many empty rows. */
@Composable
fun AddRowsDialog(title: String, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var countText by remember { mutableStateOf("5") }
    val count = countText.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("How many empty glass rows should be added under this specification?")
                OutlinedTextField(
                    value = countText,
                    onValueChange = { countText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Rows to add") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    colors = clayFieldColors(),
                )
                if (count != null && count > 0) {
                    Text("$count empty row${if (count == 1) "" else "s"} will be added.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm((count ?: 1).coerceIn(1, 500)) },
                enabled = count != null && count > 0,
            ) { Text("OK — Add Rows") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A4 document shown as a popup preview (PDF-preview pattern), not inline. */
@Composable
fun DocumentPreviewDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close preview") }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)))
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
                ) { content() }
            }
        }
    }
}

/**
 * Dropdown that is also editable: tap the arrow to pick from [options],
 * or just type a custom value (e.g. a non-standard thickness or colour).
 * The field shows [value] verbatim and syncs external changes only while
 * the field is not focused, so typing is never fought mid-edit.
 */
@Composable
fun EditableDropdown(
    label: String,
    value: String,
    options: List<String>,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf(value) }
    var expanded by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(value) {
        if (!focused && text != value) text = value
    }
    Box(modifier.heightIn(min = 48.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                text = raw
                onValueChange(raw)
            },
            label = { Text(label, maxLines = 1) },
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = clayFieldColors(),
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Show options")
                }
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = {
                        text = opt
                        onValueChange(opt)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** Animated "saved successfully" popup shown after a document save. */
@Composable
fun SaveSuccessDialog(title: String, message: String, onDismiss: () -> Unit) {
    val scale = remember { androidx.compose.animation.core.Animatable(0.55f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        scale.animateTo(
            1f,
            androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessLow,
            ),
        )
    }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(68.dp)
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                        }
                        .background(MaterialTheme.colorScheme.secondary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(36.dp),
                    )
                }
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("OK", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/**
 * Lightweight dropdown (label above value, tap to open the menu).
 * Used where opening speed matters (optimizer settings) — much cheaper
 * than a full disabled text-field stack.
 */
@Composable
fun SimpleDropdown(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .background(scheme.surface.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .clickable { expanded = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    label, maxLines = 1,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    value, maxLines = 1,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select $label")
        }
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
