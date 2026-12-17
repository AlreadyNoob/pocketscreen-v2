package io.github.alreadynoob.pocketscreen.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.alreadynoob.pocketscreen.Updater
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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

// Screens move with springs (a little overshoot, then settle) and leave with a quick fade, as Material 3 Expressive does.
private val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private val tabRoutes = Tab.entries.map { it.route }.toSet()

private const val APPEARANCE = "settings/appearance"

/**
 * The app shell: a floating bar with the three main places. Anything deeper (Appearance, and later the
 * display, auto-stop and per-app settings) is a full screen with a back button, not a sheet.
 */
@Composable
fun App(mode: ThemeMode, onMode: (ThemeMode) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = Tab.entries.any { it.route == route }
    // A newer release is announced once, a moment after start (Settings can turn the check off).
    val appCtx = LocalContext.current.applicationContext
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    LaunchedEffect(Unit) { Updater.autoCheck(appCtx) { update = it } }
    update?.let { UpdateDialog(it) { update = null } }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (onTab) FloatingTabs(
                selected = { t -> entry?.destination?.hierarchy?.any { it.route == t.route } == true },
                onPick = { t ->
                    nav.navigate(t.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        },
    ) { pad ->
        NavHost(
            nav, startDestination = Tab.Home.route, modifier = Modifier.padding(pad),
            // Between the three tabs: a quick cross-fade. Into a deeper screen: it springs in from the side and
            // the old one shifts away, then the same in reverse on back.
            enterTransition = {
                if (initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes) fadeIn(tween(140))
                else slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(tween(120))
            },
            exitTransition = {
                if (initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes) fadeOut(tween(70))
                else slideOutHorizontally(tween(220, easing = Accelerate)) { -it / 8 } + fadeOut(tween(120))
            },
            popEnterTransition = { slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { -it / 8 } + fadeIn(tween(120)) },
            popExitTransition = { slideOutHorizontally(tween(200, easing = Accelerate)) { it / 3 } + fadeOut(tween(120)) },
        ) {
            composable(Tab.Home.route) { HomeScreen(onAppSettings = { p, l -> nav.navigate("appsettings/$p/$l") }) }
            composable(Tab.Apps.route) { AppsScreen(onPick = { nav.navigate("launch/$it") }) }
            composable("launch/{pkg}") { e ->
                val pk = e.arguments?.getString("pkg") ?: ""
                LaunchScreen(pk, onBack = { nav.popBackStack() }, onLaunched = {
                    nav.navigate(Tab.Home.route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                }, onSettings = { l -> nav.navigate("appsettings/$pk/$l") })
            }
            composable("appsettings/{pkg}/{land}") { e ->
                AppSettingsScreen(e.arguments?.getString("pkg") ?: "", e.arguments?.getString("land") == "true", onBack = { nav.popBackStack() })
            }
            composable(Tab.Settings.route) { SettingsHome(mode, onOpenAppearance = { nav.navigate(APPEARANCE) }) }
            composable(APPEARANCE) { AppearanceScreen(mode, onMode, onBack = { nav.popBackStack() }) }
        }
    }
}

/** A pill that floats above the content. The open tab grows to show its name; the change springs. */
@Composable
private fun FloatingTabs(selected: (Tab) -> Boolean, onPick: (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = cs.surfaceContainerHigh, tonalElevation = 3.dp, shadowElevation = 8.dp) {
            Row(Modifier.padding(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (t in Tab.entries) {
                    val on = selected(t)
                    val bg by animateColorAsState(if (on) cs.primaryContainer else Color.Transparent, spring(stiffness = Spring.StiffnessMediumLow), label = "tabBg")
                    val fg by animateColorAsState(if (on) cs.onPrimaryContainer else cs.onSurfaceVariant, spring(stiffness = Spring.StiffnessMediumLow), label = "tabFg")
                    Row(
                        Modifier.clip(CircleShape).background(bg)
                            .animateContentSize(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow))
                            .selectable(selected = on, onClick = { onPick(t) }, role = Role.Tab)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(t.icon, contentDescription = t.label, tint = fg, modifier = Modifier.size(24.dp))
                        if (on) {
                            Spacer(Modifier.width(8.dp))
                            Text(t.label, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceScreen(mode: ThemeMode, onMode: (ThemeMode) -> Unit, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp)) {
            FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        }
        Hero("Appearance", "Choose how PocketScreen looks")
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val all = ThemeMode.entries
            for ((i, m) in all.withIndex()) {
                val on = m == mode
                val bg by animateColorAsState(if (on) cs.primaryContainer else cs.surfaceContainer, spring(stiffness = Spring.StiffnessMediumLow), label = "modeBg")
                Surface(
                    shape = groupShape(i, all.size, outer = 28.dp, inner = 6.dp, vertical = true),
                    color = bg,
                    modifier = Modifier.fillMaxWidth().selectable(selected = on, onClick = { onMode(m) }, role = Role.RadioButton),
                ) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = on, onClick = null)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(m.label, style = MaterialTheme.typography.titleMedium)
                            Text(m.sub, style = MaterialTheme.typography.bodyMedium, color = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
