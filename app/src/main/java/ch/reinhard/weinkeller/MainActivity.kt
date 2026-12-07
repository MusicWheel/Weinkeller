package ch.reinhard.weinkeller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ch.reinhard.weinkeller.ui.*

class MainActivity : ComponentActivity() {
    private val vm: WineViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { WeinkellerTheme { App(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()   // synchronisiert beim Zurückkehren in die App
    }
}

private object Routes {
    const val SHELF = "shelf"
    const val PAIRING = "pairing"
    const val SETTINGS = "settings"
    const val ADD = "add"
    const val EDIT = "edit"
    const val WEB = "web"
    const val DETAIL = "detail/{id}"
    fun detail(id: String) = "detail/$id"
}

@Composable
fun App(vm: WineViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val msg by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(msg) {
        msg?.let { snackbar.showSnackbar(it); vm.message.value = null }
    }
    val err by vm.error.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    err?.let { text ->
        AlertDialog(
            onDismissRequest = { vm.error.value = null },
            title = { Text("Fehler") },
            text = { SelectionContainer { Text(text) } },
            confirmButton = { TextButton(onClick = { vm.error.value = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { clipboard.setText(AnnotatedString(text)); vm.message.value = "Fehlertext kopiert." }) { Text("Kopieren") } }
        )
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val topLevel = route in setOf(Routes.SHELF, Routes.PAIRING, Routes.SETTINGS)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (topLevel) NavigationBar {
                NavItem(nav, route, Routes.SHELF, "Weinregal") { Icon(Icons.Default.ViewModule, null) }
                NavItem(nav, route, Routes.PAIRING, "Essen & Wein") { Icon(Icons.Default.Restaurant, null) }
                NavItem(nav, route, Routes.SETTINGS, "Einstellungen") { Icon(Icons.Default.Settings, null) }
            }
        },
        floatingActionButton = {
            if (route == Routes.SHELF) ExtendedFloatingActionButton(
                onClick = { vm.startNewDraft(); nav.navigate(Routes.ADD) },
                icon = { Icon(Icons.Default.Add, null) }, text = { Text("Flasche") }
            )
        }
    ) { pad ->
        NavHost(nav, startDestination = Routes.SHELF, modifier = Modifier.padding(pad)) {
            composable(Routes.SHELF) {
                ShelfScreen(vm, onOpen = { nav.navigate(Routes.detail(it)) }, onSettings = { nav.navigate(Routes.SETTINGS) })
            }
            composable(Routes.PAIRING) { PairingScreen(vm, onOpen = { nav.navigate(Routes.detail(it)) }) }
            composable(Routes.SETTINGS) { SettingsScreen(vm) }
            composable(Routes.ADD) {
                EditScreen(vm, onBack = { nav.popBackStack() }, onSaved = { id ->
                    nav.popBackStack()
                    nav.navigate(Routes.detail(id))
                }, onWebLookup = { nav.navigate(Routes.WEB) })
            }
            composable(Routes.EDIT) {
                EditScreen(vm, onBack = { nav.popBackStack() }, onSaved = { nav.popBackStack() }, onWebLookup = { nav.navigate(Routes.WEB) })
            }
            composable(Routes.WEB) {
                WebLookupScreen(vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.DETAIL) { e ->
                val id = e.arguments?.getString("id") ?: return@composable
                DetailScreen(vm, id, onBack = { nav.popBackStack() }, onEdit = { vm.startEditDraft(it); nav.navigate(Routes.EDIT) })
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(nav: NavHostController, current: String?, route: String, label: String, icon: @Composable () -> Unit) {
    NavigationBarItem(
        selected = current == route,
        onClick = {
            if (current != route) nav.navigate(route) {
                popUpTo(Routes.SHELF) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
        icon = icon, label = { Text(label) }
    )
}
