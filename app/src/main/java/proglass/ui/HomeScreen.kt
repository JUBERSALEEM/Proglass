package proglass.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import proglass.core.AppStore
import proglass.core.PiCalc
import proglass.core.SqmCalc

@Composable
fun HomeScreen(
    store: AppStore,
    onOpenInquiries: () -> Unit,
    onNewInquiry: () -> Unit,
    onOpenProformas: () -> Unit,
    onNewProforma: () -> Unit,
    onOpenOptimizer: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenCompanies: () -> Unit = {},
    onOpenLpos: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
) {
    val openInquiries = store.inquiries.count { it.status in listOf("Received", "Prepared", "Sent") }
    val draftPi = store.proformas.count { it.status == "Draft" }
    val totalSqm = store.proformas.sumOf { pi ->
        pi.lines.sumOf { l -> SqmCalc.total(l.w1, l.h1, l.qty) }
    }
    val pipelineValue = store.proformas.filter { it.status in listOf("Draft", "Sent") }
        .sumOf { PiCalc.totals(it).grandTotal }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // ── Hero ──────────────────────────────────────────────────────────
        Box(
            Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(Brand.Navy, Brand.NavyLight, Brand.TealDark)),
                shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp),
            ).padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ProGlass", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(
                        "Inquiries, proforma invoices\n& cutting optimization",
                        style = MaterialTheme.typography.bodyMedium, color = Brand.GlassLight,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onNewInquiry) {
                            Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(18.dp))
                            Text(" New Inquiry")
                        }
                        OutlinedButton(onClick = onNewProforma) {
                            Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(18.dp))
                            Text(" New Proforma")
                        }
                    }
                }
                BrandMark(size = 96f)
            }
        }

        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Stats ─────────────────────────────────────────────────────
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard(Modifier.weight(1f), "Inquiries", store.inquiries.size.toString(), "open: $openInquiries", Brand.TealDark)
                StatCard(Modifier.weight(1f), "Proformas", store.proformas.size.toString(), "drafts: $draftPi", Brand.NavyLight)
                StatCard(Modifier.weight(1f), "Glass (SQM)", SqmCalc.fmt3(totalSqm), "all PIs", Brand.TealDark)
            }
            if (pipelineValue > 0) {
                Text(
                    "Open proforma pipeline: ${proglass.core.Money.fmt(pipelineValue, store.currency)}",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            SectionTitle("Modules")
            ModuleCard(
                icon = Icons.Filled.List, tint = Brand.TealDark,
                title = "Inquiry",
                subtitle = "Customer enquiries with glass sizes — no pricing. Excel / CSV / PDF export, Excel / CSV import (SQM auto-calculated), convert to proforma.",
                onClick = onOpenInquiries,
            )
            ModuleCard(
                icon = Icons.Filled.Description, tint = Brand.NavyLight,
                title = "Proforma Invoice",
                subtitle = "Step 4 spec generator → Step 5 single-row grid (manual Price) → Step 6 other charges. Professional A4 PDF with Excel / CSV export and share.",
                onClick = onOpenProformas,
            )
            ModuleCard(
                icon = Icons.Filled.Business, tint = Color(0xFF0E8A7B),
                title = "Companies",
                subtitle = "Saved suppliers & customers. Every inquiry, proforma and LPO can be filed under a company — with its contacts and document history in one place.",
                onClick = onOpenCompanies,
            )
            ModuleCard(
                icon = Icons.Filled.ShoppingCart, tint = Color(0xFFB45309),
                title = "Local Purchase Orders",
                subtitle = "Confirm the order, then convert the proforma into an LPO: priced purchase order with supplier/buyer blocks, A4 PDF and Excel/CSV export.",
                onClick = onOpenLpos,
            )
            ModuleCard(
                icon = Icons.Filled.Person, tint = Color(0xFF14456E),
                title = "My Profile",
                subtitle = "Your name, contact number and company details as the app user — printed on LPOs and documents.",
                onClick = onOpenProfile,
            )
            ModuleCard(
                icon = Icons.Filled.ContentCut, tint = Color(0xFF7A4FA3),
                title = "Cutting Optimization",
                subtitle = "Ported guillotine engine: multi-strategy search, kerf & house margins, rotation, remnants, cut lists and sheet previews.",
                onClick = onOpenOptimizer,
            )
            ModuleCard(
                icon = Icons.Filled.Info, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                title = "About ProGlass",
                subtitle = "Version, terms & conditions, privacy policy, open-source licences and Play Store notes.",
                onClick = onOpenAbout,
            )

            Spacer(Modifier.height(8.dp))
            Text(
                "All data stays on this device. No account, no ads, no tracking.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "ProGlass v1.3.0 · Made for the glass industry",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, value: String, sub: String, tint: Color) {
    GlassCard(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, color = tint, fontWeight = FontWeight.Bold)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ModuleCard(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
