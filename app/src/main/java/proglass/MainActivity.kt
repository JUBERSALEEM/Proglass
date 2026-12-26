package proglass

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import proglass.ui.ProGlassBottomBar
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import proglass.core.AppStore
import proglass.ui.AboutScreen
import proglass.ui.HomeScreen
import proglass.ui.InquiryEditorScreen
import proglass.ui.InquiryListScreen
import proglass.ui.LicensesScreen
import proglass.ui.OptimizationScreen
import proglass.ui.PrivacyScreen
import proglass.ui.ProformaEditorScreen
import proglass.ui.ProformaListScreen
import proglass.ui.ProGlassTheme
import proglass.ui.SplashScreen
import proglass.ui.ProfileScreen
import proglass.ui.CompanyListScreen
import proglass.ui.CompanyDetailScreen
import proglass.ui.CompanyEditorScreen
import proglass.ui.LpoListScreen
import proglass.ui.LpoEditorScreen
import proglass.ui.TermsConsentDialog
import proglass.ui.TermsScreen
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/** App navigation destinations (single-activity, back-stack held in memory). */
sealed interface Screen {
    data object Home : Screen
    data object InquiryList : Screen
    data class InquiryEditor(val id: String?) : Screen
    data object ProformaList : Screen
    data class ProformaEditor(val id: String?) : Screen
    data object Optimize : Screen
    data object About : Screen
    data object Terms : Screen
    data object Privacy : Screen
    data object Licenses : Screen
    data object Profile : Screen
    data object Companies : Screen
    data class CompanyDetail(val id: String) : Screen
    data class CompanyEditor(val id: String?) : Screen
    data object LpoList : Screen
    data class LpoEditor(val id: String?) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Surface(Modifier.fillMaxSize()) {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val store = remember { AppStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var splashDone by remember { mutableStateOf(false) }

    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    LaunchedEffect(Unit) {
        store.load()
    }

    ProGlassTheme(themeMode = store.themeMode) {
    if (!splashDone || !store.loaded) {
        SplashScreen(onFinished = { splashDone = true })
        return@ProGlassTheme
    }

    val current = stack.lastOrNull() ?: Screen.Home
    BackHandler(enabled = stack.size > 1) { pop() }

    val tabIndex = when (current) {
        Screen.Home -> 0
        Screen.InquiryList -> 1
        Screen.ProformaList -> 2
        Screen.Companies -> 3
        Screen.Optimize -> 4
        else -> -1
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(bottom = if (tabIndex >= 0) 86.dp else 0.dp)) {
        Surface(Modifier.fillMaxSize()) {
        when (val s = current) {
            Screen.Home -> HomeScreen(
                store = store,
                onOpenInquiries = { push(Screen.InquiryList) },
                onNewInquiry = { push(Screen.InquiryEditor(null)) },
                onOpenProformas = { push(Screen.ProformaList) },
                onNewProforma = { push(Screen.ProformaEditor(null)) },
                onOpenOptimizer = { push(Screen.Optimize) },
                onOpenAbout = { push(Screen.About) },
                onOpenCompanies = { push(Screen.Companies) },
                onOpenLpos = { push(Screen.LpoList) },
                onOpenProfile = { push(Screen.Profile) },
            )
            Screen.InquiryList -> InquiryListScreen(
                store = store, onBack = { pop() },
                onOpen = { push(Screen.InquiryEditor(it)) },
                onNew = { push(Screen.InquiryEditor(null)) },
            )
            is Screen.InquiryEditor -> InquiryEditorScreen(
                store = store, inquiryId = s.id, onBack = { pop() },
                onConvertedToPi = { piId ->
                    pop() // leave the inquiry editor behind
                    push(Screen.ProformaEditor(piId))
                },
            )
            Screen.ProformaList -> ProformaListScreen(
                store = store, onBack = { pop() },
                onOpen = { push(Screen.ProformaEditor(it)) },
                onNew = { push(Screen.ProformaEditor(null)) },
            )
            is Screen.ProformaEditor -> ProformaEditorScreen(
                store = store, proformaId = s.id, onBack = { pop() },
                onOpenOptimizer = { push(Screen.Optimize) },
                onOpenLpo = { push(Screen.LpoEditor(it)) },
            )
            Screen.Optimize -> OptimizationScreen(store = store, onBack = { pop() })
            Screen.About -> AboutScreen(
                store = store, onBack = { pop() },
                onOpenTerms = { push(Screen.Terms) },
                onOpenPrivacy = { push(Screen.Privacy) },
                onOpenLicenses = { push(Screen.Licenses) },
            )
            Screen.Terms -> TermsScreen(onBack = { pop() })
            Screen.Privacy -> PrivacyScreen(onBack = { pop() })
            Screen.Licenses -> LicensesScreen(onBack = { pop() })
            Screen.Profile -> ProfileScreen(store = store, onBack = { pop() })
            Screen.Companies -> CompanyListScreen(
                store = store, onBack = { pop() },
                onOpen = { push(Screen.CompanyDetail(it)) },
                onNew = { push(Screen.CompanyEditor(null)) },
            )
            is Screen.CompanyDetail -> CompanyDetailScreen(
                store = store, companyId = s.id, onBack = { pop() },
                onEdit = { push(Screen.CompanyEditor(it)) },
                onOpenInquiry = { push(Screen.InquiryEditor(it)) },
                onOpenPi = { push(Screen.ProformaEditor(it)) },
                onOpenLpo = { push(Screen.LpoEditor(it)) },
            )
            is Screen.CompanyEditor -> CompanyEditorScreen(store = store, companyId = s.id, onBack = { pop() })
            Screen.LpoList -> LpoListScreen(
                store = store, onBack = { pop() },
                onOpen = { push(Screen.LpoEditor(it)) },
            )
            is Screen.LpoEditor -> LpoEditorScreen(store = store, lpoId = s.id, onBack = { pop() })
        }
        }
        }
        if (tabIndex >= 0) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                ProGlassBottomBar(tabIndex) { idx ->
                    stack.clear()
                    stack.add(Screen.Home)
                    when (idx) {
                        1 -> push(Screen.InquiryList)
                        2 -> push(Screen.ProformaList)
                        3 -> push(Screen.Companies)
                        4 -> push(Screen.Optimize)
                    }
                }
            }
        }
    }

    // First-run legal gate (Play Store ready): terms must be accepted
    // before the workspace is used. Choice is stored on-device.
    if (!store.termsAccepted && current !is Screen.Terms && current !is Screen.Privacy) {
        TermsConsentDialog(
            onAccept = { scope.launch { store.setTermsAccepted(true) } },
            onOpenTerms = { push(Screen.Terms) },
            onOpenPrivacy = { push(Screen.Privacy) },
        )
    }

    // Data-recovery notice (Phase 1 corrections, DA-01): shown exactly once
    // after a backup recovery or a fresh start following unrecoverable
    // damage, until the user acknowledges it. Backed by snapshot state in
    // AppStore, so ordinary recompositions never re-show it. Quarantined
    // files are preserved on disk (see StoreFile).
    store.loadWarning?.takeIf { !store.loadWarningAcknowledged }?.let { warning ->
        AlertDialog(
            onDismissRequest = { store.acknowledgeLoadWarning() },
            title = {
                Text(
                    if (store.loadWarningRecovered) "Your data was recovered"
                    else "Saved data could not be loaded"
                )
            },
            text = { Text(warning) },
            confirmButton = {
                TextButton(onClick = { store.acknowledgeLoadWarning() }) { Text("I understand") }
            },
        )
    }

    // Save-failure notice (Phase 1 corrections): a failed persist is
    // reported as a failure — never silently, never as a success.
    store.saveError?.let { error ->
        AlertDialog(
            onDismissRequest = { store.acknowledgeSaveError() },
            title = { Text("Could not save") },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = { store.acknowledgeSaveError() }) { Text("OK") }
            },
        )
    }
    }
}
