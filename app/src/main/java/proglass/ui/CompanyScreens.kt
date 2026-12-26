package proglass.ui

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import proglass.core.AppStore
import proglass.model.Company
import proglass.model.CompanyTypes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompanyTopBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = { action?.invoke() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

// ── My Profile (the app user) ───────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(store: AppStore, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val profile = store.userProfile
    var name by remember { mutableStateOf(profile.name) }
    var phone by remember { mutableStateOf(profile.phone) }
    var email by remember { mutableStateOf(profile.email) }
    var designation by remember { mutableStateOf(profile.designation) }
    var companyName by remember { mutableStateOf(profile.companyName) }
    var companyLocation by remember { mutableStateOf(profile.companyLocation) }
    var companyTrn by remember { mutableStateOf(profile.companyTrn) }
    var address by remember { mutableStateOf(profile.address) }
    var message by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = { CompanyTopBar("My Profile", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Your details as the app user. They print on Local Purchase Orders (buyer block) and are used for the document letterhead when no company letterhead is set in About.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GlassCard {
                SectionTitle("Personal details")
                Spacer(Modifier.height(6.dp))
                ProField("Full name", name, { name = it })
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Contact number", phone, { phone = it }, Modifier.weight(1f))
                    ProField("Designation", designation, { designation = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                ProField("Email", email, { email = it })
            }
            GlassCard {
                SectionTitle("My company")
                Spacer(Modifier.height(6.dp))
                ProField("Company name", companyName, { companyName = it })
                Spacer(Modifier.height(6.dp))
                ProField("Company location", companyLocation, { companyLocation = it })
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("TRN / VAT number", companyTrn, { companyTrn = it }, Modifier.weight(1f))
                    ProField("Address (short)", address, { address = it }, Modifier.weight(1f))
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            Button(
                onClick = {
                    scope.launch {
                        store.setUserProfile(
                            proglass.model.UserProfile(
                                name = name.trim(), phone = phone.trim(), email = email.trim(),
                                designation = designation.trim(), companyName = companyName.trim(),
                                companyLocation = companyLocation.trim(), companyTrn = companyTrn.trim(),
                                address = address.trim(),
                            ),
                        )
                        message = "Profile saved."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save Profile") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ── Companies list ──────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyListScreen(
    store: AppStore,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = store.companies
        .filter {
            query.isBlank() || it.name.contains(query, true) || it.contactPerson.contains(query, true) ||
                it.phone.contains(query, true) || it.location.contains(query, true)
        }
        .sortedWith(compareByDescending<Company> { it.usageCount }.thenBy { it.name.lowercase() })

    Scaffold(
        topBar = { CompanyTopBar("Companies", onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNew) { Icon(Icons.Filled.Add, "New company") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp)) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text("Search companies") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                colors = clayFieldColors(),
            )
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                GlassCard {
                    Text(
                        if (store.companies.isEmpty())
                            "No companies yet. Add the glass companies you order from and the customers you quote to — inquiries, proformas and LPOs can then be filed under each company."
                        else "No companies match your search.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { company ->
                    GlassCard(Modifier.clickable { onOpen(company.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(company.name.ifBlank { "Unnamed company" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOf(company.type, company.contactPerson, company.phone, company.location)
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                                )
                            }
                            if (company.usageCount > 0) {
                                Text(
                                    "${company.usageCount} docs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
}

// ── Company editor ──────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyEditorScreen(store: AppStore, companyId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val original = remember(companyId) { store.companies.firstOrNull { it.id == companyId } }
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var type by remember { mutableStateOf(original?.type ?: CompanyTypes.BOTH) }
    var contactPerson by remember { mutableStateOf(original?.contactPerson.orEmpty()) }
    var phone by remember { mutableStateOf(original?.phone.orEmpty()) }
    var email by remember { mutableStateOf(original?.email.orEmpty()) }
    var location by remember { mutableStateOf(original?.location.orEmpty()) }
    var trn by remember { mutableStateOf(original?.trn.orEmpty()) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }

    fun doSave() {
        if (name.isBlank()) {
            message = "Company name is required."
            return
        }
        scope.launch {
            store.saveCompany(
                Company(
                    id = original?.id ?: proglass.model.newId(),
                    name = name.trim(), type = CompanyTypes.normalize(type),
                    contactPerson = contactPerson.trim(), phone = phone.trim(), email = email.trim(),
                    location = location.trim(), trn = trn.trim(), notes = notes.trim(),
                    usageCount = original?.usageCount ?: 0, lastUsedAt = original?.lastUsedAt ?: 0L,
                ),
            )
            message = "Company saved."
            onBack()
        }
    }

    Scaffold(topBar = {
        CompanyTopBar(if (original == null) "New Company" else "Edit Company", onBack) {
            if (original != null) {
                IconButton(onClick = { showDelete = true }) {
                    Icon(Icons.Filled.Delete, "Delete company", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassCard {
                SectionTitle("Company details")
                Spacer(Modifier.height(6.dp))
                ProField("Company name *", name, { name = it })
                Spacer(Modifier.height(8.dp))
                Text("Company type", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                ChipSelectRow(CompanyTypes.ALL, type) { type = it }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Contact person", contactPerson, { contactPerson = it }, Modifier.weight(1f))
                    ProField("Contact number", phone, { phone = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                ProField("Email", email, { email = it })
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProField("Location", location, { location = it }, Modifier.weight(1f))
                    ProField("TRN / VAT number", trn, { trn = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                ProField("Notes", notes, { notes = it }, singleLine = false, minLines = 2)
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { doSave() }, modifier = Modifier.fillMaxWidth()) { Text("Save Company") }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDelete && original != null) {
        ConfirmDialog(
            title = "Delete company?",
            message = "Removes ${original.name} from saved companies. Existing documents keep their typed names and history.",
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                scope.launch {
                    store.deleteCompany(original.id)
                    onBack()
                }
            },
        )
    }
}

// ── Company page (documents filed under the company) ────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyDetailScreen(
    store: AppStore,
    companyId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenInquiry: (String) -> Unit,
    onOpenPi: (String) -> Unit,
    onOpenLpo: (String) -> Unit,
) {
    val company = store.companyById(companyId)
    Scaffold(topBar = {
        CompanyTopBar(company?.name?.ifBlank { "Company" } ?: "Company", onBack) {
            if (company != null) {
                IconButton(onClick = { onEdit(company.id) }) { Icon(Icons.Filled.Edit, "Edit company") }
            }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (company == null) {
                GlassCard { Text("This company no longer exists.", style = MaterialTheme.typography.bodyMedium) }
            } else {
            GlassCard {
                Text(company.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(company.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                listOf(
                    "Contact person" to company.contactPerson,
                    "Contact number" to company.phone,
                    "Email" to company.email,
                    "Location" to company.location,
                    "TRN / VAT" to company.trn,
                    "Notes" to company.notes,
                ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                        Text("$label: ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            val linkedInquiries = store.inquiries.filter { it.companyId == company.id }
            val linkedPis = store.proformas.filter { it.companyId == company.id }
            val linkedLpos = store.lpos.filter { it.supplierCompanyId == company.id }

            // Customer list: company contact + every customer name used on linked documents.
            val customers = linkedMapOf<String, Int>()
            if (company.contactPerson.isNotBlank()) customers[company.contactPerson] = 0
            (linkedInquiries + linkedPis).forEach { doc ->
                val n = if (doc is proglass.model.Inquiry) doc.customerName else (doc as proglass.model.ProformaInvoice).customerName
                if (n.isNotBlank() && n != company.name) customers[n] = (customers[n] ?: 0) + 1
            }
            GlassCard {
                SectionTitle("Customers & contacts")
                Spacer(Modifier.height(4.dp))
                if (customers.isEmpty()) {
                    Text("No contacts yet — link an inquiry or proforma to this company and its customer name appears here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    customers.forEach { (n, count) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (count > 0) Text("$count doc${if (count > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            GlassCard {
                SectionTitle("Inquiries (${linkedInquiries.size})")
                Spacer(Modifier.height(4.dp))
                if (linkedInquiries.isEmpty()) {
                    Text("No inquiries filed under this company yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            linkedInquiries.sortedByDescending { it.updatedAt }.forEach { inq ->
                DocListRow(
                    title = inq.number.ifBlank { "Inquiry" },
                    subtitle = listOf(inq.projectName, inq.status).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { onOpenInquiry(inq.id) },
                )
            }

            GlassCard {
                SectionTitle("Proforma Invoices (${linkedPis.size})")
                Spacer(Modifier.height(4.dp))
                if (linkedPis.isEmpty()) {
                    Text("No proformas filed under this company yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            linkedPis.sortedByDescending { it.updatedAt }.forEach { pi ->
                DocListRow(
                    title = pi.number.ifBlank { "Proforma" },
                    subtitle = listOf(
                        if (pi.piType == proglass.model.PiTypes.RECEIVED) "Received (supplier PI)" else "Issued by us",
                        pi.projectName, pi.status,
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { onOpenPi(pi.id) },
                )
            }

            GlassCard {
                SectionTitle("Local Purchase Orders (${linkedLpos.size})")
                Spacer(Modifier.height(4.dp))
                if (linkedLpos.isEmpty()) {
                    Text("No LPOs raised on this company yet. Open a proforma and tap “Create LPO from this Proforma”.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            linkedLpos.sortedByDescending { it.updatedAt }.forEach { lpo ->
                DocListRow(
                    title = lpo.number.ifBlank { "LPO" },
                    subtitle = listOf(
                        lpo.projectName, lpo.status,
                        lpo.piNumber.ifBlank { null }?.let { "via $it" }.orEmpty(),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { onOpenLpo(lpo.id) },
                )
            }
            Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DocListRow(title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            Text("Open", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
