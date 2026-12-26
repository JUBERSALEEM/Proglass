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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import proglass.core.AppStore
import proglass.core.SqmCalc

/**
 * Home — centred hero (rich glass-blue gradient, centred logo/title and
 * CTAs), centred stat cards and the module list, matching the senior-Ux
 * reference layout. Primary navigation lives in the floating bottom bar
 * ([ProGlassBottomBar]): Home · Inquiries · Proforma · Companies · Cut Opt.
 */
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(14.dp))
        HeroCard(onNewInquiry = onNewInquiry, onNewProforma = onNewProforma)
        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Modifier.weight(1f), "Inquiries", store.inquiries.size.toString(), "open: $openInquiries", Brand.TealDark)
            StatCard(Modifier.weight(1f), "Proformas", store.proformas.size.toString(), "drafts: $draftPi", Brand.Navy)
            StatCard(Modifier.weight(1f), "Glass (SQM)", SqmCalc.fmt3(totalSqm), "all PIs", Brand.TealDark)
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "MODULES",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.2.sp,
            )
            Text("7 tools", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ModuleCard(
                icon = Icons.Filled.Assignment, tint = Brand.TealDark,
                title = "Inquiry",
                subtitle = "Customer enquiries with glass sizes — no pricing. Excel / CSV / PDF export & convert to proforma.",
                onClick = onOpenInquiries,
            )
            ModuleCard(
                icon = Icons.Filled.Description, tint = Brand.NavyLight,
                title = "Proforma Invoice",
                subtitle = "Step 4 spec generator, Step 5 single-row grid & Step 6 charges. Professional A4 PDF export.",
                onClick = onOpenProformas,
            )
            ModuleCard(
                icon = Icons.Filled.Business, tint = Brand.TealDark,
                title = "Companies",
                subtitle = "Saved suppliers & customers. File inquiries, proformas and LPOs with full document history.",
                onClick = onOpenCompanies,
            )
            ModuleCard(
                icon = Icons.Filled.ShoppingCart, tint = Color(0xFFB45309),
                title = "Local Purchase Orders",
                subtitle = "Convert confirmed proformas into priced LPOs with supplier/buyer blocks & PDF export.",
                onClick = onOpenLpos,
            )
            ModuleCard(
                icon = Icons.Filled.Person, tint = Brand.NavyLight,
                title = "My Profile",
                subtitle = "Your name, contact number and company details — printed on LPOs and documents.",
                onClick = onOpenProfile,
            )
            ModuleCard(
                icon = Icons.Filled.ContentCut, tint = Color(0xFF7A4FA3),
                title = "Cutting Optimization",
                subtitle = "Guillotine engine: kerf & house margins, rotation, remnants, cut lists & sheet previews.",
                onClick = onOpenOptimizer,
            )
            ModuleCard(
                icon = Icons.Filled.Info, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                title = "About ProGlass",
                subtitle = "Version, themes (Business / Clay), currency, terms & conditions, privacy and licences.",
                onClick = onOpenAbout,
            )
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "All data stays on this device. No account, no ads, no tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            "ProGlass v1.6.0 · Made for the glass industry",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
    }
}

/** Centred rich-blue glass hero with logo tile, badge and dual CTAs. */
@Composable
private fun HeroCard(onNewInquiry: () -> Unit, onNewProforma: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Brand.NavyDeep, Brand.Navy, Brand.TealDark))),
    ) {
        // Decorative glass squares, top-right.
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 26.dp, end = 30.dp)
                .size(74.dp).graphicsLayer(rotationZ = 18f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp)),
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            BrandMark(size = 40f)
        }

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF2EE6C8)))
                Spacer(Modifier.width(6.dp))
                Text("Offline-First Studio", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "ProGlass",
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Inquiries, proforma invoices &\ncutting optimization",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onNewInquiry,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.TealDark, contentColor = Color.White),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("New Inquiry", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onNewProforma,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("New Proforma", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, value: String, sub: String, tint: Color) {
    GlassCard(modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = tint, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun ModuleCard(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            Icon(
                Icons.Filled.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}

// ── Floating bottom menu bar (Android-style primary navigation) ─────────────

@Composable
fun ProGlassBottomBar(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val clay = LocalClayMode.current
    val shape = RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .shadow(if (clay) 14.dp else 3.dp, shape, ambientColor = Color(0xFF0A3D91).copy(alpha = 0.18f), spotColor = Color(0xFF0A3D91).copy(alpha = 0.22f))
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomBarItem(Icons.Filled.Home, "Home", selectedIndex == 0) { onSelect(0) }
            BottomBarItem(Icons.Filled.Assignment, "Inquiries", selectedIndex == 1) { onSelect(1) }
            BottomBarItem(Icons.Filled.Description, "Proforma", selectedIndex == 2) { onSelect(2) }
            BottomBarItem(Icons.Filled.Business, "Companies", selectedIndex == 3) { onSelect(3) }
            BottomBarItem(Icons.Filled.ContentCut, "Cut Opt", selectedIndex == 4) { onSelect(4) }
        }
    }
}

@Composable
private fun BottomBarItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Brand.TealDark else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    Column(
        Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
        )
    }
}
