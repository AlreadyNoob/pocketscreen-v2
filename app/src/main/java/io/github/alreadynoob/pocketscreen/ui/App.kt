package io.github.alreadynoob.pocketscreen.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Default.Home),
    Apps("apps", "Apps", Icons.Default.Apps),
    Settings("settings", "Settings", Icons.Default.Settings),
}

// Material's "emphasized" curves: quick to start, soft landing. Short durations keep it feeling snappy.
private val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val PUSH_MS = 240
private const val POP_MS = 200
private val tabRoutes = Tab.entries.map { it.route }.toSet()

private const val APPEARANCE = "settings/appearance"

/**
 * The app shell: a bottom bar with the three main places. Anything deeper (Appearance, and later the
 * display, auto-stop and per-app settings) is a full screen with a back button, not a sheet.
 */
@Composable
fun App(mode: ThemeMode, onMode: (ThemeMode) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = Tab.entries.any { it.route == route }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (onTab) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                for (t in Tab.entries) {
                    NavigationBarItem(
                        selected = entry?.destination?.hierarchy?.any { it.route == t.route } == true,
                        onClick = {
                            nav.navigate(t.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        NavHost(
            nav, startDestination = Tab.Home.route, modifier = Modifier.padding(pad),
            // Between the three tabs: a quick cross-fade. Into a deeper screen: it slides in from the side and
            // the old one shifts away, then the same in reverse on back. No slow fades.
            enterTransition = {
                if (initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes) fadeIn(tween(120))
                else slideInHorizontally(tween(PUSH_MS, easing = Decelerate)) { it / 4 } + fadeIn(tween(100))
            },
            exitTransition = {
                if (initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes) fadeOut(tween(70))
                else slideOutHorizontally(tween(PUSH_MS, easing = Accelerate)) { -it / 8 } + fadeOut(tween(100))
            },
            popEnterTransition = { slideInHorizontally(tween(POP_MS, easing = Decelerate)) { -it / 8 } + fadeIn(tween(100)) },
            popExitTransition = { slideOutHorizontally(tween(POP_MS, easing = Accelerate)) { it / 4 } + fadeOut(tween(100)) },
        ) {
            composable(Tab.Home.route) { HomeScreen() }
            composable(Tab.Apps.route) { AppsScreen(onPick = { nav.navigate("launch/$it") }) }
            composable("launch/{pkg}") { e ->
                LaunchScreen(e.arguments?.getString("pkg") ?: "", onBack = { nav.popBackStack() }, onLaunched = {
                    nav.navigate(Tab.Home.route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                })
            }
            composable(Tab.Settings.route) { SettingsScreen(mode, onOpenAppearance = { nav.navigate(APPEARANCE) }) }
            composable(APPEARANCE) { AppearanceScreen(mode, onMode, onBack = { nav.popBackStack() }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Placeholder(title: String, text: String) {
    Column(Modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(title = { Text(title) })
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(mode: ThemeMode, onOpenAppearance: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(title = { Text("Settings") })
        Surface(
            onClick = onOpenAppearance,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Text(mode.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceScreen(mode: ThemeMode, onMode: (ThemeMode) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Appearance") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
        Column(Modifier.selectableGroup().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in ThemeMode.entries) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (m == mode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().selectable(selected = m == mode, onClick = { onMode(m) }, role = Role.RadioButton),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = m == mode, onClick = null)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(m.label, style = MaterialTheme.typography.titleMedium)
                            Text(m.sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
