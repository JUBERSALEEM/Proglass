package proglass.ui
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.launch

const val APP_VERSION_LABEL = "1.7.0"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegalScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

@Composable
private fun LegalSections(sections: List<Pair<String, String>>) {
    sections.forEach { (heading, body) ->
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    heading,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Tappable legal row (icon tile + title/subtitle + chevron) on the About page. */
@Composable
private fun LegalRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(42.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Label/value row used by the App information card. */
@Composable
private fun InfoKvRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
}

@Composable
fun AboutScreen(
    store: AppStore,
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var currencyText by remember(store.currency) { mutableStateOf(store.currency) }
    var taxText by remember(store.defaultTaxPercent) { mutableStateOf(store.defaultTaxPercent.toString()) }
    var companyNameText by remember(store.companyName) { mutableStateOf(store.companyName) }
    var companyLocationText by remember(store.companyLocation) { mutableStateOf(store.companyLocation) }
    var companyTrnText by remember(store.companyTrn) { mutableStateOf(store.companyTrn) }
    var savedPopup by remember { mutableStateOf<String?>(null) }

    LegalScaffold(title = "About ProGlass", onBack = onBack) {
        GlassCard {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrandMark(size = 92f)
                Text("ProGlass", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Box(
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        "Version $APP_VERSION_LABEL",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    "Glass inquiries, proforma invoices and cutting optimization — built for glass fabricators, traders and project teams.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Offline-first", "No permissions", "No ads · No tracking").forEach { chip ->
                        Box(
                            Modifier.background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                chip,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        GlassCard {
            SectionTitle("What ProGlass does")
            Spacer(Modifier.height(6.dp))
            listOf(
                "Inquiry — capture customer enquiries and glass sizes (W1/H1/W2/H2/Qty) with automatic SQM. No pricing in inquiries, by design.",
                "Proforma Invoice — Step 4 spec generator (SGU/DGU/LAM/DGU+LAM builds, no price maths), Step 5 single-row dimension grid with manual Price per SQM, Step 6 other charges & wastage. Documents print as professional A4 pages.",
                "Cutting optimization — the desktop guillotine engine ported to Android: house margins, kerf, rotation, multi-strategy search, remnants and cut lists.",
                "Documents — Excel (.xlsx), CSV and professional A4 PDF export for inquiries, proformas, LPOs and cut lists, with an identical on-screen A4 preview. Import Excel/CSV glass sizes; SQM is always recalculated on-device.",
                "Companies & LPO — save suppliers/customers once and file every document under them; confirm the order and convert the proforma into a Local Purchase Order with one tap.",
                "Fully offline — no account, no ads, no analytics. Your documents never leave this device unless you share or save them yourself.",
            ).forEach {
                Row(Modifier.padding(vertical = 3.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 2.dp))
                    Text("  $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }

        GlassCard {
            SectionTitle("Defaults")
            Spacer(Modifier.height(8.dp))
            CurrencyPicker("Default currency", currencyText) { currencyText = it }
            Spacer(Modifier.height(10.dp))
            Text("App theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            ChipSelectRow(listOf(Brand.MODE_BUSINESS, Brand.MODE_CLAY), store.themeMode) { mode ->
                scope.launch { store.setThemeMode(mode) }
            }
            Text(
                if (store.themeMode == Brand.MODE_CLAY)
                    "Clay — claymorphism: soft inflated clay surfaces on a matte board."
                else
                    "Business — flat, professional navy & white. The two themes stay completely separate.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = taxText,
                onValueChange = { taxText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Default tax % on new proformas") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(Modifier.height(12.dp))
            Text("Company letterhead (printed on A4 PDFs)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = companyNameText,
                onValueChange = { companyNameText = it },
                label = { Text("Company name (blank = ProGlass)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = companyLocationText,
                onValueChange = { companyLocationText = it },
                label = { Text("Company location / address line") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = companyTrnText,
                onValueChange = { companyTrnText = it },
                label = { Text("TRN / VAT number") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                scope.launch {
                    store.setCurrency(currencyText.ifBlank { "AED" })
                    store.setDefaultTaxPercent(taxText.toDoubleOrNull() ?: 5.0)
                    store.setCompany(companyNameText, companyLocationText, companyTrnText)
                    savedPopup = "Your preferences were saved."
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save defaults") }
        }

        GlassCard {
            SectionTitle("Legal & licences")
            Spacer(Modifier.height(4.dp))
            LegalRow(Icons.Filled.Description, "Terms & Conditions of Use", "Rules for using ProGlass", onOpenTerms)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            LegalRow(Icons.Filled.Lock, "Privacy Policy", "How your data stays on this device", onOpenPrivacy)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            LegalRow(Icons.Filled.List, "Open-source licences", "Third-party components & licences", onOpenLicenses)
        }

        GlassCard {
            SectionTitle("App information")
            Spacer(Modifier.height(4.dp))
            InfoKvRow("Version", APP_VERSION_LABEL)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            InfoKvRow("Package", "com.proglass")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            InfoKvRow("Android", "8.0+ (API 26) · Target 15 (API 35)")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            InfoKvRow("Permissions", "None")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            InfoKvRow("Internet", "Not used — fully offline")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            InfoKvRow("Ads & analytics", "None")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            InfoKvRow("Data storage", "On this device only")
            Spacer(Modifier.height(8.dp))
            Text(
                "ProGlass is an estimator and document tool. Always verify sizes, rates, taxes and cutting plans against your supplier sheets and local regulations before production or billing.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        savedPopup?.let { msg ->
            SaveSuccessDialog(title = "Preferences Saved", message = msg) { savedPopup = null }
        }
        Text(
            "© ${java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)} ProGlass. All rights reserved.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun TermsScreen(onBack: () -> Unit) = LegalScaffold("Terms & Conditions", onBack) {
    Text("Effective 26 December 2026", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LegalSections(TERMS_SECTIONS)
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) = LegalScaffold("Privacy Policy", onBack) {
    Text("Effective 26 December 2026", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LegalSections(PRIVACY_SECTIONS)
}

@Composable
fun LicensesScreen(onBack: () -> Unit) = LegalScaffold("Open-source licences", onBack) {
    GlassCard {
        Text(
            "ProGlass is built entirely on free and open-source software and Android platform APIs. " +
                "No paid SDKs, no ad networks and no analytics libraries are included.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    LegalSections(LICENSE_SECTIONS)
}

/** First-run consent gate shown before the workspace opens. */
@Composable
fun TermsConsentDialog(onAccept: () -> Unit, onOpenTerms: () -> Unit, onOpenPrivacy: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { /* must accept to use the app */ },
        title = { Text("Welcome to ProGlass") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Before you start, please review and accept our Terms & Conditions and Privacy Policy. " +
                        "ProGlass works fully offline — your inquiries, invoices and cutting plans are stored only on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = onOpenTerms, modifier = Modifier.fillMaxWidth()) { Text("Read Terms & Conditions") }
                OutlinedButton(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth()) { Text("Read Privacy Policy") }
                Text(
                    "By tapping “I accept”, you agree to these terms. Estimates and documents generated by the app must be verified by you before production use or billing.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onAccept, modifier = Modifier.fillMaxWidth()) { Text("I accept — continue") }
        },
    )
}

val TERMS_SECTIONS: List<Pair<String, String>> = listOf(
    "1. Acceptance of terms" to
        "By installing or using ProGlass (\"the App\") you agree to these Terms & Conditions of Use. " +
        "If you do not agree, do not use the App. These terms are written to satisfy app-store requirements " +
        "for a business/utility application and may be updated in future releases; the version inside the App (About → Terms) always prevails.",
    "2. What the App does" to
        "ProGlass helps glass businesses record customer inquiries, prepare proforma invoices (pricing estimator, " +
        "dimension grid and other charges), and generate 2D guillotine cutting-optimization plans. It exports " +
        "Excel, CSV and PDF documents and imports glass-size lists from Excel/CSV files you choose.",
    "3. Estimates — verify before you rely" to
        "Rates, SQM/TLM quantities, taxes, wastage and cutting plans produced by the App are estimates calculated " +
        "from the inputs you provide (including house margin/kerf defaults used by the optimizer). The 0.5 m² minimum " +
        "billable SQM rule and Step 4 yield/margin formulas follow the reference desktop workflow, but they may not " +
        "match your supplier's terms. You are responsible for verifying all dimensions, quantities, prices, taxes " +
        "and cut plans before quoting a customer, cutting glass, or issuing a taxable document.",
    "4. No warranty" to
        "The App is provided \"as is\" without warranty of any kind, express or implied, including merchantability, " +
        "fitness for a particular purpose, and non-infringement. To the maximum extent permitted by law, the developer " +
        "is not liable for indirect, incidental or consequential damages (lost profit, wasted material, rework, or " +
        "third-party claims) arising from use of the App.",
    "5. Your data & device" to
        "Inquiries, invoices, stock sheets and plans are stored locally on your device. The App has no accounts and " +
        "performs no network communication. You are responsible for device security, backups, and for documents you " +
        "choose to share or save. Uninstalling the App permanently deletes its local data, and the App never backs up your data to any cloud service.",
    "6. Acceptable use" to
        "Do not use the App for unlawful purposes, to misrepresent prices or taxes, or to infringe third-party rights. " +
        "Customer names and project details you enter remain your responsibility.",
    "7. Tax & legal compliance" to
        "Tax percentages, invoice fields and document wording are fully editable and are provided for convenience only. " +
        "You are solely responsible for compliance with tax, invoicing and consumer-protection laws in your jurisdiction, " +
        "and for obtaining professional advice where needed.",
    "8. Third-party components" to
        "The App bundles free and open-source components under their respective licences (see About → Open-source licences). " +
        "No paid services are required to use any feature.",
    "9. Changes & termination" to
        "We may update or discontinue features in future versions. You may stop using the App at any time by uninstalling it.",
    "10. Intellectual property" to
        "The ProGlass name, logo and application code are protected by copyright and other applicable laws. " +
        "Your business data, documents and designs that you create with the App remain yours. Open-source components " +
        "bundled in the App remain under their respective licences (see Open-source licences).",
    "11. Limitation of liability" to
        "To the maximum extent permitted by applicable law, the developer's total liability arising from the App is " +
        "limited to the greatest extent permitted by law — the App is provided free of charge — and in no event shall " +
        "the developer be liable for indirect, special, incidental or consequential damages, including lost business, " +
        "wasted glass or rework, caused by reliance on estimates, dimensions or cutting plans generated by the App.",
    "12. Changes to these terms" to
        "We may revise these terms in a future release. The version shown inside the App (About → Terms & Conditions) " +
        "is the version that applies to that release. Continued use after an update means you accept the revised terms.",
    "13. Contact" to
        "Questions about these terms: use the contact/support details shown on the app's store listing.",
)

val PRIVACY_SECTIONS: List<Pair<String, String>> = listOf(
    "Summary" to
        "ProGlass is an offline app. We do not collect, transmit, sell or share any personal or business data. " +
        "There is no account, no advertising identifier, no analytics and no crash-reporting SDK in the App.",
    "Data stored on your device" to
        "Inquiries (customer/project/salesman names, glass sizes), proforma invoices, stock sheets and optimization " +
        "results are saved in the App's private storage on your device so you can reopen them. App preferences " +
        "(currency, default tax, terms acceptance) are stored the same way.",
    "Files you choose to open or share" to
        "When you import an Excel/CSV file or export/share/save a document, the system file picker and share sheet " +
        "handle the transfer. The App itself never uploads your files anywhere. Files you export go only to the " +
        "destination or app you explicitly pick.",
    "Permissions" to
        "The App requests no Android permissions: no internet, no location, no contacts, no camera and no broad " +
        "storage access. File access uses the Android Storage Access Framework and a FileProvider limited to the " +
        "App's own export cache.",
    "Data retained & deletion" to
        "Your data remains on this device until you delete individual records inside the App or uninstall the App. " +
        "Cloud backup of app data is disabled, so your ProGlass data is never uploaded to a cloud backup service. " +
        "Export and keep copies of any documents you need before uninstalling the App.",
    "Children" to
        "ProGlass is a business tool and is not directed at children. It contains no user-generated public content, " +
        "chat, or social features.",
    "Data safety summary" to
        "For app-store data-safety declarations: ProGlass collects no data and shares no data. All information entered " +
        "in the App (inquiries, invoices, companies, stock sheets and cutting plans) is processed and stored locally " +
        "on your device. The App has no accounts, so no account data is held by the developer.",
    "Security" to
        "Your data is kept in the App's private on-device storage, which other apps cannot access under normal Android " +
        "permissions. The App makes no network connections, so your data cannot be intercepted or uploaded from within " +
        "the App. Keep your device screen-lock enabled and its software updated to protect your documents.",
    "Changes" to
        "If this policy changes, the updated text will be shown inside the App (About → Privacy Policy) and on the " +
        "store listing before the new version is released.",
    "Questions" to
        "Privacy questions: contact the developer via the support contact on the app's store listing.",
)

val LICENSE_SECTIONS: List<Pair<String, String>> = listOf(
    "AndroidX & Jetpack Compose (Google)" to "Apache License 2.0 — androidx.core, activity-compose, compose UI/Material 3, material-icons-extended.",
    "Kotlin & kotlinx.coroutines (JetBrains)" to "Apache License 2.0 — Kotlin standard library and coroutines-android.",
    "Android platform APIs" to "Provided by the Android Open Source Project under the Apache License 2.0 / platform terms. PDF export uses android.graphics.pdf.PdfDocument; file sharing uses the platform Storage Access Framework and FileProvider.",
    "Excel / CSV / PDF generation" to
        "Implemented in-app for ProGlass: .xlsx files are written as standard Office Open XML (ZIP + XML) and read back " +
        "with the platform XML pull parser; CSV uses an in-app RFC 4180-style parser; PDFs are drawn with the platform " +
        "PdfDocument API. No third-party document library is bundled.",
    "ProGlass application code" to
        "© the ProGlass developer. The pricing formulas (Step 4), SQM rules (Step 5) and charge templates (Step 6) are " +
        "ported from the reference desktop application; the Android optimizer is a port of the reference guillotine engine.",
)
