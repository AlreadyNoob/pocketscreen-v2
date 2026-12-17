package io.github.alreadynoob.pocketscreen.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.clickable
import io.github.alreadynoob.pocketscreen.Updater
import io.github.alreadynoob.pocketscreen.Macro
import io.github.alreadynoob.pocketscreen.Freezer
import io.github.alreadynoob.pocketscreen.Apps
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.AppSettings
import io.github.alreadynoob.pocketscreen.Debug
import io.github.alreadynoob.pocketscreen.Vd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val BATTERY = 0
private const val TEMP = 1
private const val MINUTES = 2
private const val CLOCK = 3

private fun limitLabel(ctx: Context, kind: Int, v: Int): String = when {
    v <= 0 -> "Off"
    kind == BATTERY -> "$v%"
    kind == TEMP -> "$v°C"
    kind == CLOCK -> Vd.clockText(ctx, v - 1)
    v < 60 -> "$v min"
    v == 60 -> "1 hour"
    v % 60 == 0 -> "${v / 60} hours"
    else -> "${v / 60}h ${v % 60}m"
}

private fun hzLabel(v: Int) = if (v <= 0) "Auto" else "$v Hz"
private fun opLabel(v: Int) = if (v == 0) "Invisible" else "$v%"

/** The Settings tab: every option in one scrolling list, grouped in sections. Appearance opens its own screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHome(mode: ThemeMode, onOpenAppearance: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    update?.let { UpdateDialog(it) { update = null } }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Hero("Settings")
            Surface(
                onClick = onOpenAppearance,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Default.Palette, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, size = 52.dp, radius = 18.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        Text(mode.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Section("General") {
                DisplaySizeRow()
                RefreshRow(AppSettings.refreshRate(ctx), null) { AppSettings.setRefreshRate(ctx, it) }
                RowBase("Restore sound", "Give sound back to all muted apps", onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { Vd.restoreAllAudio(ctx.applicationContext) }
                        Toast.makeText(ctx, "Sound restored", Toast.LENGTH_SHORT).show()
                    }
                }) {}
            }

            Section(
                "Auto-stop defaults",
                "Used by apps with no setting of their own. Stopping closes the app and removes its display. Low battery only applies when not charging. Overheating uses the battery temperature and applies even while charging.",
            ) {
                LimitRow("Stop at low battery", BATTERY, listOf(10, 15, 20, 30, 50), AppSettings.autoStopBattery(ctx), 1, 99, "Custom battery level (%, 1–99)") {
                    AppSettings.setAutoStopBattery(ctx, it)
                }
                LimitRow("Stop when overheating", TEMP, listOf(40, 42, 45, 48, 50), AppSettings.autoStopTemp(ctx), 30, 60, "Custom temperature (°C, 30–60)") {
                    AppSettings.setAutoStopTemp(ctx, it)
                }
                LimitRow("Stop app after running", MINUTES, listOf(15, 30, 60, 120, 240), AppSettings.autoStopMinutes(ctx), 1, 1440, "Custom time (minutes, 1–1440)") {
                    AppSettings.setAutoStopMinutes(ctx, it)
                }
                LimitRow("Stop app at time", CLOCK, listOf(6, 7, 8, 9, 10).map { it * 60 + 1 }, AppSettings.autoStopAt(ctx), 0, 0, null) {
                    AppSettings.setAutoStopAt(ctx, it)
                    Vd.refreshDeadlines(ctx.applicationContext)
                }
            }

            Section("Behavior") {
                ToggleRow("Back gesture controls the app", "On: back in the viewer goes back inside the app. Off: back does nothing.", AppSettings.backGesture(ctx)) {
                    AppSettings.setBackGesture(ctx, it)
                }
                ToggleRow("Hide apps from Recents", "Apps you launch won't appear in Recents while running here. Applies to the next launch.", AppSettings.hideFromRecents(ctx)) {
                    AppSettings.setHideFromRecents(ctx, it)
                }
                ToggleRow("Suppress keyboard requests", "Keyboard only opens from the keyboard icon in the viewer.", AppSettings.suppressKeyboard(ctx)) {
                    AppSettings.setSuppressKeyboard(ctx, it)
                }
                ToggleRow("Lock rotation in viewer", "The viewer stays in the display's orientation and never rotates when you turn the phone. Applies the next time you open the viewer.", AppSettings.lockRotation(ctx)) {
                    AppSettings.setLockRotation(ctx, it)
                }
                ToggleRow("Show memory and CPU", "Shows each running app's memory and CPU use on Home and at the top of the viewer.", AppSettings.showStats(ctx)) {
                    AppSettings.setShowStats(ctx, it)
                }
                ToggleRow("Show taps", "Shows a small circle where you touch the viewer. Also in the viewer's menu.", AppSettings.showTaps(ctx)) {
                    AppSettings.setShowTaps(ctx, it)
                }
                ToggleRow("Confirm before launching", "Asks first when an app is started from Quick launch or a Relaunch button.", AppSettings.confirmLaunch(ctx)) {
                    AppSettings.setConfirmLaunch(ctx, it)
                }
                ToggleRow("Confirm before stopping an app", "Asks first when you tap Stop on an app. Turn off to stop it straight away.", AppSettings.confirmStop(ctx)) {
                    AppSettings.setConfirmStop(ctx, it)
                }
            }

            val pcts = (0..100 step 5).toList()
            Section("Floating buttons", "Drag them anywhere in the viewer. Portrait and landscape remember their own spots.") {
                SliderRow(
                    "Button size", "Size of the floating buttons: exit full screen and the macro button. Applies the next time you open the viewer.",
                    (70..150 step 10).toList(), AppSettings.floatScale(ctx), { "$it%" },
                ) { AppSettings.setFloatScale(ctx, it) }
                SliderRow(
                    "Macro button opacity", "How visible the macro button is. Even when invisible it stays where you left it, and tapping that spot opens the macro controls. Applies the next time you open the viewer.",
                    pcts, AppSettings.macroOpacity(ctx), { opLabel(it) },
                ) { AppSettings.setMacroOpacity(ctx, it) }
                SliderRow(
                    "Exit button opacity", "How visible the exit full screen button is. Even when invisible it stays where you left it, and tapping that spot leaves full screen. Applies the next time you open the viewer.",
                    pcts, AppSettings.exitOpacity(ctx), { opLabel(it) },
                ) { AppSettings.setExitOpacity(ctx, it) }
                SliderRow(
                    "Exit button fades when idle", "The exit full screen button fades after it hasn't been touched for this long. Tapping it still leaves full screen.",
                    listOf(0, 3, 5, 10, 20), AppSettings.exitFadeSecs(ctx), { if (it == 0) "Off" else "After $it s" },
                ) { AppSettings.setExitFadeSecs(ctx, it) }
                SliderRow(
                    "Exit button when faded", "How visible the exit full screen button is once it has faded. Used only when it fades when idle.",
                    pcts, AppSettings.exitFadedOpacity(ctx), { opLabel(it) },
                ) { AppSettings.setExitFadedOpacity(ctx, it) }
            }

            Section("Updates") {
                RowBase("Check for updates", "You have ${Updater.currentVersion(ctx)}", onClick = {
                    Toast.makeText(ctx, "Checking for updates…", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Updater.check(ctx.applicationContext) }
                        when (r) {
                            is Updater.Result.Newer -> update = r.release
                            is Updater.Result.UpToDate -> Toast.makeText(ctx, "You're up to date", Toast.LENGTH_SHORT).show()
                            is Updater.Result.Failed -> Toast.makeText(ctx, "Couldn't check: ${r.why}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {}
                ToggleRow("Check automatically", "Looks for a new release on GitHub at most twice a day.", Updater.autoEnabled(ctx)) { Updater.setAutoEnabled(ctx, it) }
            }

            Section("Debug") {
                ToggleRow("Debug log", "Saves a log file you can share. Off by default.", Debug.enabled(ctx)) { Debug.setEnabled(ctx, it) }
                RowBase("Share log file", "Send the saved log as text", onClick = {
                    val t = Debug.text(ctx)
                    if (t.isBlank()) Toast.makeText(ctx, "The log is empty", Toast.LENGTH_SHORT).show()
                    else {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t)
                        ctx.startActivity(Intent.createChooser(send, "Share log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) {}
                RowBase("Clear log file", "Delete everything saved so far", onClick = {
                    Debug.clear(ctx)
                    Toast.makeText(ctx, "Log cleared", Toast.LENGTH_SHORT).show()
                }) {}
            }
        }
    }
}

// ---- building blocks ----

@Composable
private fun Section(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
    )
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
    if (note != null) {
        Text(
            note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun RowBase(title: String, sub: String?, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(Modifier.fillMaxWidth().then(click).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(initial) }
    RowBase(title, sub, onClick = { on = !on; onChange(on) }) { Switch(checked = on, onCheckedChange = null) }
}

/** A row that shows the current choice and opens a list of options. [extra] adds more controls under the list. */
@Composable
private fun ChoiceRow(
    title: String, note: String?, initial: Int, label: (Int) -> String, options: List<Pair<String, Int>>,
    extra: (@Composable (pick: (Int) -> Unit) -> Unit)? = null, onPick: (Int) -> Unit,
) {
    var value by remember { mutableIntStateOf(initial) }
    var open by remember { mutableStateOf(false) }
    fun pick(v: Int) { value = v; onPick(v); open = false }
    RowBase(title, null, onClick = { open = true }) {
        Text(label(value), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                Column(Modifier.selectableGroup()) {
                    for ((text, v) in options) {
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = v == value, onClick = { pick(v) }, role = Role.RadioButton).padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = v == value, onClick = null)
                            Text(text, Modifier.padding(start = 16.dp))
                        }
                    }
                }
                extra?.invoke { pick(it) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { open = false }) { Text("Close") } },
    )
}

/** An auto-stop limit: Off, a few presets, and a custom value (a number, or a time of day for the clock). */
@Composable
private fun LimitRow(title: String, kind: Int, presets: List<Int>, current: Int, min: Int, max: Int, customLabel: String?, default: Int? = null, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val opts = ArrayList<Pair<String, Int>>()
    // A per-app row can follow the value from Settings (-1). When that value is already Off, a separate "Off" would repeat it.
    if (default != null) opts.add("Default (${limitLabel(ctx, kind, default)})" to -1)
    if (default == null || default != 0) opts.add("Off" to 0)
    for (c in presets) opts.add(limitLabel(ctx, kind, c) to c)
    // A value typed earlier that isn't one of the presets still shows, so it can be seen and replaced.
    if (current > 0 && current !in presets) opts.add(limitLabel(ctx, kind, current) to current)
    val shown = if (default == 0 && current == 0) -1 else current
    ChoiceRow(title, null, shown, { if (it < 0) "Default (${limitLabel(ctx, kind, default ?: 0)})" else limitLabel(ctx, kind, it) }, opts, extra = { pick ->
        if (kind == CLOCK) {
            TextButton(onClick = {
                val base = if (current > 0) current - 1 else 7 * 60
                TimePickerDialog(ctx, { _, h, m -> pick(h * 60 + m + 1) }, base / 60, base % 60, DateFormat.is24HourFormat(ctx)).show()
            }, modifier = Modifier.padding(top = 8.dp)) { Text("Pick a time") }
        } else if (customLabel != null) {
            var text by remember { mutableStateOf("") }
            val n = text.toIntOrNull()
            val ok = n != null && n in min..max
            OutlinedTextField(
                value = text, onValueChange = { t -> if (t.length <= 4 && t.all { it.isDigit() }) text = t },
                label = { Text(customLabel) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            TextButton(onClick = { if (ok) pick(n!!) }, enabled = ok) { Text("Set") }
        }
    }, onPick = onPick)
}

/** The display refresh rate: Auto, a preset or a custom number. A per-app row ([default] set) can follow Settings. */
@Composable
private fun RefreshRow(current: Int, default: Int?, onPick: (Int) -> Unit) {
    val presets = listOf(30, 60, 90, 120, 144)
    val opts = ArrayList<Pair<String, Int>>()
    if (default != null) opts.add("Default (${hzLabel(default)})" to -1)
    opts.add(hzLabel(0) to 0)
    for (v in presets) opts.add(hzLabel(v) to v)
    if (current > 0 && current !in presets) opts.add(hzLabel(current) to current)
    ChoiceRow(
        "Refresh rate",
        "Applies the next time the app is launched. Android rounds it to a rate your screen can show, so it can't go above the phone's own maximum.",
        current, { if (it < 0) "Default (${hzLabel(default ?: 0)})" else hzLabel(it) }, opts,
        extra = { pick ->
            var text by remember { mutableStateOf("") }
            val n = text.toIntOrNull()
            val ok = n != null && n in 1..AppSettings.MAX_HZ
            OutlinedTextField(
                value = text, onValueChange = { t -> if (t.length <= 3 && t.all { it.isDigit() }) text = t },
                label = { Text("Custom rate (Hz, 1–${AppSettings.MAX_HZ})") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            TextButton(onClick = { if (ok) pick(n!!) }, enabled = ok) { Text("Set") }
        },
        onPick = onPick,
    )
}

/** An on/off option that can also follow the switch in Settings: -1 = same as Settings, 0 = off, 1 = on. */
@Composable
private fun TriRow(title: String, sub: String, current: Int, defaultOn: Boolean, onChange: (Int) -> Unit) {
    val opposite = if (defaultOn) 0 else 1
    fun label(v: Int) = if (v < 0) "Same as Settings (${if (defaultOn) "On" else "Off"})" else if (v == 1) "On" else "Off"
    // An explicit choice equal to the default is the same thing as following it.
    ChoiceRow(title, sub, if (current == opposite) opposite else -1, { label(it) }, listOf(-1, opposite).map { label(it) to it }, onPick = onChange)
}

@Composable
private fun SliderRow(title: String, note: String, stops: List<Int>, initial: Int, label: (Int) -> String, save: (Int) -> Unit) {
    var pos by remember {
        val i = stops.indices.minByOrNull { abs(stops[it] - initial) } ?: 0
        mutableFloatStateOf(i.toFloat())
    }
    val idx = pos.roundToInt().coerceIn(0, stops.lastIndex)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(label(stops[idx]), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = pos, onValueChange = { pos = it },
            onValueChangeFinished = { save(stops[pos.roundToInt().coerceIn(0, stops.lastIndex)]) },
            valueRange = 0f..stops.lastIndex.toFloat(), steps = (stops.size - 2).coerceAtLeast(0),
        )
    }
}

/** The default size of new displays: width, height (or "match my screen's shape") and DPI. */
@Composable
private fun DisplaySizeRow() {
    val ctx = LocalContext.current
    var cfg by remember { mutableStateOf(Vd.sizeCfg(ctx)) }
    var open by remember { mutableStateOf(false) }
    val p = Vd.sizeFor(ctx, false, cfg)
    RowBase("Display size", "Portrait ${p.first}x${p.second} · ${p.third} DPI", onClick = { open = true }) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) {
        fun save(c: Vd.SizeCfg) {
            Vd.saveSizeCfg(ctx, c)
            cfg = c
            open = false
            val n = Vd.sizeFor(ctx, false, c)
            Toast.makeText(ctx, "New displays: ${n.first}x${n.second}", Toast.LENGTH_SHORT).show()
        }
        SizeDialog(
            "Display size", "Default for new displays. Existing displays keep their size. An app can use its own size instead.", cfg, "Reset",
            onSave = { save(it) }, onReset = { save(Vd.SizeCfg(true, Vd.DEF_WIDTH, 1600, Vd.DEF_DPI)) }, onDismiss = { open = false },
        )
    }
}

/** Everything that is set for one app. Reached from the app's menu or from its Launch screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(pkg: String, landscape: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val label = remember(pkg) { Apps.label(ctx, pkg) }
    var cfg by remember(pkg) { mutableStateOf(Vd.appCfg(ctx, pkg)) }
    val isPreset = remember(pkg) { Vd.presetOf(ctx, pkg) != null }
    var land by remember(pkg) { mutableStateOf(Vd.presetOf(ctx, pkg) ?: landscape) }
    var sizeOpen by remember { mutableStateOf(false) }
    val sz = Vd.sizeFor(ctx, land, cfg)
    if (sizeOpen) SizeDialog(
        label, "Size for this app only. Applies the next time it launches.", cfg ?: Vd.sizeCfg(ctx), "Use default size",
        onSave = { Vd.setAppCfg(ctx, pkg, it); cfg = it; sizeOpen = false },
        onReset = { Vd.setAppCfg(ctx, pkg, null); cfg = null; sizeOpen = false },
        onDismiss = { sizeOpen = false },
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Row(Modifier.padding(top = 8.dp)) {
            FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        }
        Row(Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, 56)
            Column(Modifier.padding(start = 16.dp)) {
                Text(label, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Section("Display", "Applies the next time the app is launched.") {
            if (isPreset) ChoiceRow(
                "Orientation", null, if (land) 1 else 0, { if (it == 1) "Landscape" else "Portrait" }, listOf("Portrait" to 0, "Landscape" to 1),
            ) { land = it == 1; Vd.savePreset(ctx, pkg, land) }
            RowBase("Display size", "${if (land) "Landscape" else "Portrait"} · ${sz.first}x${sz.second} · ${sz.third} DPI", onClick = { sizeOpen = true }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RefreshRow(AppSettings.appRefreshRate(ctx, pkg), AppSettings.refreshRate(ctx)) { AppSettings.setAppRefreshRate(ctx, pkg, it) }
        }

        Section("Auto-stop", "Each one can follow the default from Settings, be off, or have its own value for this app.") {
            LimitRow("Stop at low battery", BATTERY, listOf(10, 15, 20, 30, 50), AppSettings.appBattery(ctx, pkg), 1, 99, "Custom battery level (%, 1–99)", AppSettings.autoStopBattery(ctx)) {
                AppSettings.setAppBattery(ctx, pkg, it)
            }
            LimitRow("Stop when overheating", TEMP, listOf(40, 42, 45, 48, 50), AppSettings.appTemp(ctx, pkg), 30, 60, "Custom temperature (°C, 30–60)", AppSettings.autoStopTemp(ctx)) {
                AppSettings.setAppTemp(ctx, pkg, it)
            }
            LimitRow("Stop after running", MINUTES, listOf(15, 30, 60, 120, 240), AppSettings.appMinutes(ctx, pkg), 1, 1440, "Custom time (minutes, 1–1440)", AppSettings.autoStopMinutes(ctx)) {
                AppSettings.setAppMinutes(ctx, pkg, it)
            }
            LimitRow("Stop at time", CLOCK, listOf(6, 7, 8, 9, 10).map { it * 60 + 1 }, AppSettings.appAt(ctx, pkg), 0, 0, null, AppSettings.autoStopAt(ctx)) {
                AppSettings.setAppAt(ctx, pkg, it)
                Vd.refreshDeadlines(app)
            }
        }

        val freezeNote = remember(pkg) { Freezer.status(ctx, pkg) }
        Section("Power") {
            ToggleRow(
                "Pause when the screen is off",
                "Stops the app like switching away from it while the screen is off, and brings it back when the screen is on." +
                    if (freezeNote.isEmpty()) "" else "\nLast time: $freezeNote",
                AppSettings.freezeWhenOff(ctx, pkg),
            ) {
                AppSettings.setFreezeWhenOff(ctx, pkg, it)
                if (!it) Thread { Freezer.forget(app, pkg) }.start()
            }
        }

        Section("Sound") {
            ToggleRow(
                "Allow audio focus while muted",
                "Muted apps are normally refused audio focus. Allow it if the app misbehaves; it stays silent but may pause other apps' audio.",
                AppSettings.audioFocus(ctx, pkg),
            ) {
                AppSettings.setAudioFocus(ctx, pkg, it)
                // Apply now if the app is muted and running; otherwise it applies at the next launch.
                Thread { if (Vd.isMuted(app, pkg) && Vd.liveSessionPkgs(app).contains(pkg)) Vd.setMuted(app, pkg, true) }.start()
            }
        }

        Section("Viewer", "Take effect the next time you open the viewer.") {
            ToggleRow("Open in full screen", "The display fills the screen; a floating bubble opens the controls.", AppSettings.fullscreen(ctx, pkg)) { AppSettings.setFullscreen(ctx, pkg, it) }
            ToggleRow("Touch input", "Off makes the viewer view-only: touches on the display are ignored. The keyboard still works.", AppSettings.touchInput(ctx, pkg)) { AppSettings.setTouchInput(ctx, pkg, it) }
            ToggleRow("Macro", "Shows the macro button in the viewer. Turning it off also stops this app's running macro.", AppSettings.macroEnabled(ctx, pkg)) { on ->
                AppSettings.setMacroEnabled(ctx, pkg, on)
                if (!on) Thread {
                    try {
                        Vd.refreshInfo()
                        Vd.displays.toList().filter { d -> Vd.tasks(d.id).any { it.second == pkg } }.forEach { Macro.stop(it.id) }
                    } catch (_: Throwable) {}
                }.start()
            }
            TriRow("Suppress keyboard requests", "Keyboard only opens from the keyboard icon.", AppSettings.appSuppressKeyboard(ctx, pkg), AppSettings.suppressKeyboard(ctx)) { AppSettings.setAppSuppressKeyboard(ctx, pkg, it) }
            TriRow("Back gesture controls the app", "Back inside the viewer goes back inside the app.", AppSettings.appBackGesture(ctx, pkg), AppSettings.backGesture(ctx)) { AppSettings.setAppBackGesture(ctx, pkg, it) }
        }
    }
}
