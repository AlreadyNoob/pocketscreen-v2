package io.github.alreadynoob.pocketscreen.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.AppSettings
import io.github.alreadynoob.pocketscreen.Apps
import io.github.alreadynoob.pocketscreen.Debug
import io.github.alreadynoob.pocketscreen.Launcher
import io.github.alreadynoob.pocketscreen.Ui
import io.github.alreadynoob.pocketscreen.Vd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun hzText(hz: Int): String = if (hz > 0) "$hz Hz" else "Auto"

/** What a new launch of [pkg] would get that the running display doesn't have. Empty = nothing differs. */
private fun changedSettings(app: Context, pkg: String, landscape: Boolean, d: Vd.Disp?): List<String> {
    if (d == null) return emptyList()
    val out = ArrayList<String>()
    val (w, h, dpi) = Vd.sizeFor(app, d.landscape, Vd.appCfg(app, pkg))
    if (d.w != w || d.h != h || (d.dpi > 0 && d.dpi != dpi)) out.add("size")
    if (d.fps != Vd.refreshFor(app, pkg)) out.add("refresh rate")
    if (d.landscape != landscape) out.add("orientation")
    return out
}

/**
 * Starting an app, with every question that can come first: "Launch X?" when Settings asks for it, a warning for PocketScreen
 * itself, a home screen or a core system app, a relaunch offer when the running display's settings have changed, and a notice
 * on phones that can't run apps on a second display. Show the questions with [LaunchDialogs].
 */
class LaunchCtl(private val app: Context, private val scope: CoroutineScope, private val after: () -> Unit = {}) {
    sealed class Ask {
        class Confirm(val pkg: String, val landscape: Boolean, val then: () -> Unit) : Ask()
        class Sensitive(val pkg: String, val why: String, val then: () -> Unit) : Ask()
        class Relaunch(val pkg: String, val landscape: Boolean, val changes: List<String>, val then: () -> Unit) : Ask()
        object Unsupported : Ask()
    }

    var ask by mutableStateOf<Ask?>(null)

    private fun toast(s: String, long: Boolean = false) = Ui.toast(app, s, long)

    /** A tap on Quick launch or a Relaunch button: asks "Launch X?" first when Settings says so. [before] runs once it goes ahead. */
    fun tap(pkg: String, landscape: Boolean, before: () -> Unit = {}, onUp: () -> Unit = {}) {
        val go = { before(); launch(pkg, landscape, onUp = onUp) }
        if (!AppSettings.confirmLaunch(app)) { go(); return }
        scope.launch {
            val running = withContext(Dispatchers.IO) { Vd.displayOf(pkg) != null }
            if (running) go() else ask = Ask.Confirm(pkg, landscape, go)
        }
    }

    fun launch(pkg: String, landscape: Boolean, checked: Boolean = false, onUp: () -> Unit = {}) {
        scope.launch {
            if (!checked) {
                val why = withContext(Dispatchers.IO) { if (Vd.displayOf(pkg) == null) Vd.sensitiveReason(app, pkg) else null }
                if (why != null) { ask = Ask.Sensitive(pkg, why) { launch(pkg, landscape, true, onUp) }; return@launch }
            }
            // Already running: say so, or offer a relaunch when size, refresh rate or orientation changed since it started.
            val changes = withContext(Dispatchers.IO) { Vd.displayOf(pkg)?.let { changedSettings(app, pkg, landscape, Vd.display(it)) } }
            if (changes != null) {
                if (changes.isEmpty()) toast("${Apps.label(app, pkg)} is already running")
                else ask = Ask.Relaunch(pkg, landscape, changes) {
                    scope.launch {
                        withContext(Dispatchers.IO) { Vd.stopAppAndDisplay(app, pkg) }
                        launch(pkg, landscape, true, onUp)
                    }
                }
                return@launch
            }
            if (!withContext(Dispatchers.IO) { Vd.supportsSecondaryDisplays() }) {
                Debug.write("Blocked launch of $pkg: this phone reports no support for apps on secondary displays.")
                ask = Ask.Unsupported
                return@launch
            }
            toast("Launching ${Apps.label(app, pkg)}…")
            val r = withContext(Dispatchers.IO) { Launcher.launch(app, pkg, landscape) }
            after()
            if (r.endsWith("is running")) onUp() else toast(r, long = true)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LaunchDialogs(ctl: LaunchCtl) {
    val a = ctl.ask ?: return
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val close = { ctl.ask = null }
    when (a) {
        is LaunchCtl.Ask.Confirm -> {
            val name = Apps.label(ctx, a.pkg)
            val sz = Vd.sizeFor(ctx, a.landscape, Vd.appCfg(ctx, a.pkg))
            val hz = AppSettings.effectiveRefreshRate(ctx, a.pkg)
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Launch $name?") },
                text = {
                    Column {
                        Text("$name opens on a hidden display, so it won't take over your screen. You can open it from here whenever you want to see it.")
                        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (t in listOf(if (a.landscape) "Landscape" else "Portrait", "${sz.first}×${sz.second}", "${sz.third} DPI", hzText(hz)))
                                Chip(t, cs.surfaceContainerHighest, cs.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { close(); a.then() }) { Text("Launch") } },
                dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
            )
        }
        is LaunchCtl.Ask.Sensitive -> AlertDialog(
            onDismissRequest = close,
            title = { Text("Launch ${Apps.label(ctx, a.pkg)}?") },
            text = { Text("This is ${a.why}. Opening it on a hidden display can make the phone's screen, buttons or gestures act strangely, or close PocketScreen. Only go on if you're sure.") },
            confirmButton = { TextButton(onClick = { close(); a.then() }) { Text("Launch anyway") } },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
        is LaunchCtl.Ask.Relaunch -> {
            val name = Apps.label(ctx, a.pkg)
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Relaunch $name?") },
                text = { Text("$name is already running, but its ${a.changes.joinToString(" and ")} changed since it started. Relaunching closes the app and starts it again with the new settings.") },
                confirmButton = { TextButton(onClick = { close(); a.then() }) { Text("Relaunch") } },
                dismissButton = { TextButton(onClick = close) { Text("Keep running") } },
            )
        }
        LaunchCtl.Ask.Unsupported -> AlertDialog(
            onDismissRequest = close,
            title = { Text("Not supported on this phone") },
            text = {
                Text(
                    "Android on this phone says it cannot run apps on extra displays. This is common on low-memory \"Go\" phones. " +
                        "Apps would open on the main screen instead of a hidden display, so PocketScreen doesn't launch them. No developer setting changes this."
                )
            },
            confirmButton = { TextButton(onClick = close) { Text("OK") } },
        )
    }
}
