package io.github.alreadynoob.pocketscreen.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.AppSettings
import io.github.alreadynoob.pocketscreen.Apps
import io.github.alreadynoob.pocketscreen.Debug
import io.github.alreadynoob.pocketscreen.Ui
import io.github.alreadynoob.pocketscreen.Vd
import io.github.alreadynoob.pocketscreen.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** An app's icon in a soft rounded square. */
@Composable
internal fun AppIcon(pkg: String, size: Int = 48) {
    val bmp by rememberAppIcon(pkg)
    val b = bmp
    val shape = RoundedCornerShape((size * 0.3f).dp)
    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size.dp).clip(shape))
    else Box(Modifier.size(size.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

/** "3:42 AM", or "Nov 11, 3:42 AM" when it wasn't today. */
private fun stopTime(ctx: android.content.Context, whenMs: Long): String {
    val time = android.text.format.DateFormat.getTimeFormat(ctx).format(java.util.Date(whenMs))
    val day = java.text.SimpleDateFormat("yyyyDDD", java.util.Locale.US)
    if (day.format(java.util.Date(whenMs)) == day.format(java.util.Date())) return time
    return java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(whenMs)) + ", " + time
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(onAppSettings: (String, Boolean) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val act = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var bump by remember { mutableIntStateOf(0) }
    val status by rememberStatus(bump)
    val scope = rememberCoroutineScope()
    val stats by rememberAppStats(status.rows.map { it.pkg })
    val ctl = remember { LaunchCtl(ctx, scope) { bump++ } }
    LaunchDialogs(ctl)
    var stopAsk by remember { mutableStateOf<RunRow?>(null) }
    var stopAll by remember { mutableStateOf(false) }
    fun stopNow(pkg: String) { scope.launch { withContext(Dispatchers.IO) { Debug.write(Vd.stopAppAndDisplay(ctx, pkg)) }; bump++ } }
    stopAsk?.let { r ->
        AlertDialog(
            onDismissRequest = { stopAsk = null },
            title = { Text("Stop ${r.label}?") },
            text = { Text("This closes the app. Anything unsaved in it is lost.") },
            confirmButton = { TextButton(onClick = { stopAsk = null; stopNow(r.pkg) }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { stopAsk = null }) { Text("Cancel") } },
        )
    }
    if (stopAll) AlertDialog(
        onDismissRequest = { stopAll = false },
        title = { Text("Stop everything?") },
        text = { Text("This closes every app on the hidden displays and destroys the displays.") },
        confirmButton = {
            TextButton(onClick = {
                stopAll = false
                scope.launch { withContext(Dispatchers.IO) { Vd.stopAll(ctx) }; bump++ }
            }) { Text("Stop all") }
        },
        dismissButton = { TextButton(onClick = { stopAll = false }) { Text("Cancel") } },
    )
    val ready = status.shizukuRunning && status.permitted && status.connected
    val anything = status.rows.isNotEmpty() || status.empty.isNotEmpty()
    val sub = when {
        !status.loaded -> null
        !ready -> "Not connected"
        status.rows.isEmpty() -> "Ready, nothing is running"
        status.rows.size == 1 -> "1 app running"
        else -> "${status.rows.size} apps running"
    }
    val gray = cs.surfaceContainerHighest
    val onGray = cs.onSurfaceVariant
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Hero("PocketScreen", sub, trailing = {
                if (ready && anything) PillButton("Stop all", { stopAll = true }, icon = Icons.Default.Close, look = Look.Danger)
            })
        }
        if (status.loaded && !ready) item {
            ConnectCard(status, onGrant = { Shizuku.requestPermission(100) }, onConnect = { Vd.connect(ctx, force = true); bump++ })
        }
        if (status.loaded && ready && !anything && status.crashes.isEmpty() && status.stops.isEmpty()) item {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Default.PhoneAndroid, cs.secondaryContainer, cs.onSecondaryContainer, size = 56.dp, radius = 20.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text("Nothing is running", style = MaterialTheme.typography.titleMedium)
                        Text("A hidden display is created when you launch an app. Pick one in the Apps tab.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        // Apps that closed on their own, and apps an auto-stop limit stopped: one tap brings them back.
        items(status.crashes, key = { "crash${it.pkg}" }) { c ->
            val mins = ((System.currentTimeMillis() - c.whenMs) / 60000L).coerceAtLeast(0)
            EndedCard(
                c.pkg, "Closed unexpectedly · " + (if (mins < 1) "Just now" else "${Vd.fmtMinutes(mins)} ago"), cs.error,
                if (c.reason.isNotBlank()) listOf("Reason: ${c.reason}") else emptyList(),
                onRelaunch = { ctl.tap(c.pkg, c.landscape, before = { Vd.clearCrash(ctx, c.pkg) }) },
                onDismiss = { Vd.clearCrash(ctx, c.pkg); bump++ },
                modifier = Modifier.animateItem(),
            )
        }
        items(status.stops, key = { "stop${it.pkg}" }) { a ->
            EndedCard(
                a.pkg, "Auto-stopped · ${a.kind}", cs.tertiary,
                listOfNotNull(a.detail.takeIf { it.isNotBlank() }, "Ran for ${Vd.fmtMinutes(a.ranMin)} · Stopped at ${stopTime(ctx, a.whenMs)}"),
                onRelaunch = { ctl.tap(a.pkg, a.landscape, before = { Vd.clearAutoStop(ctx, a.pkg) }) },
                onDismiss = { Vd.clearAutoStop(ctx, a.pkg); bump++ },
                modifier = Modifier.animateItem(),
            )
        }
        items(status.rows, key = { it.pkg }) { r ->
            var menu by remember { mutableStateOf(false) }
            Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().animateItem()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(r.pkg, 60)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(r.label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Display #${r.disp.id}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("App settings") }, onClick = { menu = false; onAppSettings(r.pkg, r.disp.landscape) })
                                DropdownMenuItem(
                                    text = { Text("Stop app") },
                                    onClick = { menu = false; if (AppSettings.confirmStop(ctx)) stopAsk = r else stopNow(r.pkg) },
                                )
                                if (r.shared) DropdownMenuItem(text = { Text("Move to its own display") }, onClick = {
                                    menu = false
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            val id = Vd.createDisplay(ctx, r.disp.landscape, Vd.appCfg(ctx, r.pkg), Vd.refreshFor(ctx, r.pkg))
                                            if (id >= 0) Debug.write("Move ${r.pkg} to #$id:\n" + Vd.exec("am display move-stack ${r.taskId} $id"))
                                            Thread.sleep(600)
                                        }
                                        bump++
                                    }
                                })
                            }
                        }
                    }
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(if (r.disp.landscape) "Landscape" else "Portrait", gray, onGray)
                        Chip("${r.disp.w}×${r.disp.h}", gray, onGray)
                        if (r.disp.dpi > 0) Chip("${r.disp.dpi} DPI", gray, onGray)
                        Chip(hzText(r.disp.fps), gray, onGray)
                        r.session?.let { Chip("Running $it", cs.primaryContainer, cs.onPrimaryContainer) }
                        r.remaining?.let { Chip(it, cs.primaryContainer, cs.onPrimaryContainer) }
                        if (r.freeze) Chip("Pauses when screen is off", cs.primaryContainer, cs.onPrimaryContainer)
                        val sm = stats
                        if (sm != null) {
                            val s = sm[r.pkg]
                            Chip(Vd.memText(s), cs.primaryContainer, cs.onPrimaryContainer)
                            Chip(Vd.cpuText(s), cs.primaryContainer, cs.onPrimaryContainer)
                        }
                    }
                    r.limits?.let { Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                    Spacer(Modifier.height(16.dp))
                    PillButton("Open viewer", onClick = {
                        act.startActivity(Intent(act, ViewerActivity::class.java)
                            .putExtra(ViewerActivity.EXTRA_DISPLAY, r.disp.id).putExtra(ViewerActivity.EXTRA_PKG, r.pkg))
                    }, modifier = Modifier.fillMaxWidth(), icon = Icons.Default.Fullscreen, big = true)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        PillButton(
                            if (r.muted) "Muted" else "Sound on",
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { Debug.write("${if (r.muted) "Unmute" else "Mute"} ${r.label}:\n" + Vd.setMuted(ctx, r.pkg, !r.muted)) }
                                    bump++
                                }
                            },
                            modifier = Modifier.weight(1f),
                            icon = if (r.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            look = if (r.muted) Look.Warn else Look.Tonal,
                            shape = groupShape(0, 2),
                        )
                        PillButton(
                            "Stop",
                            onClick = { if (AppSettings.confirmStop(ctx)) stopAsk = r else stopNow(r.pkg) },
                            modifier = Modifier.weight(1f), icon = Icons.Default.Close, look = Look.Danger, shape = groupShape(1, 2),
                        )
                    }
                }
            }
        }
        // Displays with no app on them (an app that was killed leaves one behind until it is cleaned up).
        items(status.empty, key = { "empty${it.id}" }) { d ->
            Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().animateItem()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Default.PhoneAndroid, cs.secondaryContainer, cs.onSecondaryContainer, size = 60.dp, radius = 18.dp)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text("Empty display", style = MaterialTheme.typography.titleLarge)
                            Text("Display #${d.id}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(if (d.landscape) "Landscape" else "Portrait", gray, onGray)
                        Chip("${d.w}×${d.h}", gray, onGray)
                        if (d.dpi > 0) Chip("${d.dpi} DPI", gray, onGray)
                        Chip(hzText(d.fps), gray, onGray)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        PillButton(
                            "Open viewer",
                            onClick = { act.startActivity(Intent(act, ViewerActivity::class.java).putExtra(ViewerActivity.EXTRA_DISPLAY, d.id)) },
                            modifier = Modifier.weight(1f), icon = Icons.Default.Fullscreen, look = Look.Tonal, shape = groupShape(0, 2),
                        )
                        PillButton(
                            "Destroy",
                            onClick = { scope.launch { withContext(Dispatchers.IO) { Vd.destroyDisplay(ctx, d.id) }; bump++ } },
                            modifier = Modifier.weight(1f), icon = Icons.Default.Delete, look = Look.Danger, shape = groupShape(1, 2),
                        )
                    }
                }
            }
        }
        // Quick launch: apps saved for one-tap launch.
        if (ready && status.presets.isNotEmpty()) {
            item { Text("Quick launch", Modifier.padding(start = 8.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for ((i, p) in status.presets.withIndex()) {
                        val (pkg, land) = p
                        var menu by remember(pkg) { mutableStateOf(false) }
                        val src = remember(pkg) { MutableInteractionSource() }
                        val sz = Vd.sizeFor(ctx, land, Vd.appCfg(ctx, pkg))
                        Surface(
                            onClick = { ctl.tap(pkg, land) }, interactionSource = src,
                            shape = groupShape(i, status.presets.size, outer = 28.dp, inner = 6.dp, vertical = true),
                            color = cs.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().springPress(src, 0.98f),
                        ) {
                            Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(pkg, 48)
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(Apps.label(ctx, pkg), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pkg, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Chip(if (land) "Landscape" else "Portrait", gray, onGray)
                                        Chip("${sz.first}×${sz.second}", gray, onGray)
                                        Chip("${sz.third} DPI", gray, onGray)
                                        Chip(hzText(AppSettings.effectiveRefreshRate(ctx, pkg)), gray, onGray)
                                    }
                                }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        DropdownMenuItem(text = { Text("App settings") }, onClick = { menu = false; onAppSettings(pkg, land) })
                                        DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; Vd.removePreset(ctx, pkg); bump++ })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** An app that closed on its own, or was stopped by an auto-stop limit, with a button to start it again. */
@Composable
private fun EndedCard(
    pkg: String, headline: String, headColor: Color, lines: List<String>,
    onRelaunch: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, 56)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(Apps.label(ctx, pkg), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(headline, style = MaterialTheme.typography.bodyMedium, color = headColor)
                    for (l in lines) Text(l, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Relaunch") }, onClick = { menu = false; onRelaunch() })
                        DropdownMenuItem(text = { Text("Dismiss") }, onClick = { menu = false; onDismiss() })
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            PillButton("Relaunch", onRelaunch, Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow, look = Look.Tonal)
        }
    }
}

@Composable
private fun ConnectCard(s: Status, onGrant: () -> Unit, onConnect: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val (title, text) = when {
                !s.shizukuRunning -> "Shizuku isn't running" to "Start Shizuku (wireless debugging is enough), then come back."
                !s.permitted -> "Permission needed" to "PocketScreen needs Shizuku's permission to create hidden displays."
                else -> "Not connected" to "The service that controls the hidden displays isn't connected yet."
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Default.Warning, cs.tertiary, cs.onTertiary, size = 48.dp, radius = 16.dp)
                Text(title, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.titleLarge, color = cs.onTertiaryContainer)
            }
            Text(text, style = MaterialTheme.typography.bodyLarge, color = cs.onTertiaryContainer)
            if (s.shizukuRunning && !s.permitted) PillButton("Grant Shizuku permission", onGrant, Modifier.fillMaxWidth())
            else if (s.shizukuRunning) PillButton("Connect service", onConnect, Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(onPick: (String) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val cs = MaterialTheme.colorScheme
    var ready by remember { mutableStateOf(Apps.ready) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Apps.load(ctx) { ready = true } }
    val list = remember(ready, query) {
        val q = query.trim().lowercase()
        Apps.list.filter { q.isEmpty() || it.key.contains(q) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item { Hero("Apps", if (ready) "${Apps.list.size} apps you can open" else null) }
        stickyHeader {
            Box(Modifier.fillMaxWidth().background(cs.background).padding(bottom = 12.dp)) {
                TextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear") } },
                    placeholder = { Text("Search apps") },
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
                        focusedContainerColor = cs.surfaceContainerHigh, unfocusedContainerColor = cs.surfaceContainerHigh,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        itemsIndexed(list, key = { _, a -> a.pkg }) { i, a ->
            val src = remember { MutableInteractionSource() }
            Surface(
                onClick = { onPick(a.pkg) }, interactionSource = src,
                shape = groupShape(i, list.size, outer = 28.dp, inner = 6.dp, vertical = true),
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp).springPress(src, 0.98f),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.pkg, 44)
                    Text(a.label, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LaunchScreen(pkg: String, onBack: () -> Unit, onLaunched: () -> Unit, onSettings: (Boolean) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val label = remember(pkg) { Apps.label(ctx, pkg) }
    val suggested = remember(pkg) { Apps.list.firstOrNull { it.pkg == pkg }?.landscape }
    var landscape by remember(pkg) { mutableStateOf(Vd.presetOf(ctx, pkg) ?: suggested ?: false) }
    var cfg by remember(pkg) { mutableStateOf(Vd.appCfg(ctx, pkg)) }
    var saved by remember(pkg) { mutableStateOf(Vd.presetOf(ctx, pkg) != null) }
    var sizeOpen by remember { mutableStateOf(false) }
    val ctl = remember(pkg) { LaunchCtl(ctx, scope) }
    LaunchDialogs(ctl)
    if (sizeOpen) SizeDialog(
        title = label, note = "Size for this app only. Other apps keep the default from Settings.",
        initial = cfg ?: Vd.sizeCfg(ctx), resetLabel = "Use default size",
        onSave = { Vd.setAppCfg(ctx, pkg, it); cfg = it; sizeOpen = false },
        onReset = { Vd.setAppCfg(ctx, pkg, null); cfg = null; sizeOpen = false },
        onDismiss = { sizeOpen = false },
    )
    fun pick(land: Boolean) {
        landscape = land
        // An app saved for one-tap launch keeps the orientation picked here.
        if (saved) Vd.savePreset(ctx, pkg, land)
    }
    val size = Vd.sizeFor(ctx, landscape, cfg)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Row(Modifier.padding(top = 8.dp)) {
            FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        }
        Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(pkg, 96)
            Text(label, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Opens on its own hidden display", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
        }
        Text("Orientation", Modifier.padding(start = 8.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            PillButton(
                if (suggested == false) "Portrait · suggested" else "Portrait", onClick = { pick(false) }, modifier = Modifier.weight(1f),
                icon = if (!landscape) Icons.Default.Check else null,
                look = if (!landscape) Look.Filled else Look.Tonal, shape = groupShape(0, 2),
            )
            PillButton(
                if (suggested == true) "Landscape · suggested" else "Landscape", onClick = { pick(true) }, modifier = Modifier.weight(1f),
                icon = if (landscape) Icons.Default.Check else null,
                look = if (landscape) Look.Filled else Look.Tonal, shape = groupShape(1, 2),
            )
        }
        Spacer(Modifier.height(20.dp))
        // The display size for this app only; the default from Settings is used unless one is set here.
        Surface(onClick = { sizeOpen = true }, shape = MaterialTheme.shapes.large, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(if (cfg != null) "Custom size" else "Default size", style = MaterialTheme.typography.titleMedium)
                Text("${size.first}×${size.second} · ${size.third} DPI", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        Surface(onClick = { onSettings(landscape) }, shape = MaterialTheme.shapes.large, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text("App settings", style = MaterialTheme.typography.titleMedium)
                Text("Refresh rate, auto-stop, power, sound and viewer options", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        PillButton(
            if (saved) "Remove from Quick launch" else "Save for one-tap launch",
            onClick = {
                if (saved) { Vd.removePreset(ctx, pkg); saved = false }
                else {
                    Vd.savePreset(ctx, pkg, landscape); saved = true
                    Ui.toast(ctx, "Saved with ${if (landscape) "landscape" else "portrait"} and this size")
                }
            },
            modifier = Modifier.fillMaxWidth(), look = Look.Outlined,
        )
        Spacer(Modifier.height(24.dp))
        PillButton(
            "Confirm and launch",
            onClick = { ctl.launch(pkg, landscape, onUp = onLaunched) },
            modifier = Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow, big = true,
        )
    }
}
