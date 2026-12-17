package io.github.alreadynoob.pocketscreen.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.AppSettings
import io.github.alreadynoob.pocketscreen.Apps
import io.github.alreadynoob.pocketscreen.Launcher
import io.github.alreadynoob.pocketscreen.Vd
import io.github.alreadynoob.pocketscreen.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** An app's icon in a soft rounded square. */
@Composable
private fun AppIcon(pkg: String, size: Int = 48) {
    val bmp by rememberAppIcon(pkg)
    val b = bmp
    val shape = RoundedCornerShape((size * 0.3f).dp)
    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size.dp).clip(shape))
    else Box(Modifier.size(size.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

@Composable
private fun StatChips(s: Vd.Stat?) {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip(Vd.memText(s), cs.primaryContainer, cs.onPrimaryContainer)
        Chip(Vd.cpuText(s), cs.primaryContainer, cs.onPrimaryContainer)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val ctx = LocalContext.current.applicationContext
    val act = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var bump by remember { mutableIntStateOf(0) }
    val status by rememberStatus(bump)
    val scope = rememberCoroutineScope()
    val stats by rememberAppStats(status.rows.map { it.pkg })
    var stopAsk by remember { mutableStateOf<RunRow?>(null) }
    stopAsk?.let { r ->
        AlertDialog(
            onDismissRequest = { stopAsk = null },
            title = { Text("Stop ${r.label}?") },
            text = { Text("This closes the app and removes its hidden display.") },
            confirmButton = {
                TextButton(onClick = {
                    stopAsk = null
                    scope.launch { withContext(Dispatchers.IO) { Vd.stopAppAndDisplay(ctx, r.pkg) }; bump++ }
                }) { Text("Stop") }
            },
            dismissButton = { TextButton(onClick = { stopAsk = null }) { Text("Cancel") } },
        )
    }
    val ready = status.shizukuRunning && status.permitted && status.connected
    val sub = when {
        !status.loaded -> null
        !ready -> "Not connected"
        status.rows.isEmpty() -> "Ready, nothing is running"
        status.rows.size == 1 -> "1 app running"
        else -> "${status.rows.size} apps running"
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Hero("PocketScreen", sub) }
        if (status.loaded && !ready) item {
            ConnectCard(status, onGrant = { Shizuku.requestPermission(100) }, onConnect = { Vd.connect(ctx, force = true); bump++ })
        }
        if (status.loaded && ready && status.rows.isEmpty() && status.empty.isEmpty()) item {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Default.PhoneAndroid, cs.secondaryContainer, cs.onSecondaryContainer, size = 56.dp, radius = 20.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text("Nothing is running", style = MaterialTheme.typography.titleMedium)
                        Text("Pick an app in the Apps tab to open it on a hidden display.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        items(status.rows, key = { it.pkg }) { r ->
            Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().animateItem()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(r.pkg, 60)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(r.label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Display #${r.disp.id} · ${r.disp.w}×${r.disp.h}" + (r.session?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    val sm = stats
                    if (sm != null) {
                        Box(Modifier.padding(top = 12.dp)) { StatChips(sm[r.pkg]) }
                    }
                    Spacer(Modifier.height(16.dp))
                    PillButton("Open viewer", onClick = {
                        act.startActivity(Intent(act, ViewerActivity::class.java)
                            .putExtra(ViewerActivity.EXTRA_DISPLAY, r.disp.id).putExtra(ViewerActivity.EXTRA_PKG, r.pkg))
                    }, modifier = Modifier.fillMaxWidth(), icon = Icons.Default.Fullscreen, big = true)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        PillButton(
                            if (r.muted) "Muted" else "Sound on",
                            onClick = { scope.launch { withContext(Dispatchers.IO) { Vd.setMuted(ctx, r.pkg, !r.muted) }; bump++ } },
                            modifier = Modifier.weight(1f),
                            icon = if (r.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            look = if (r.muted) Look.Warn else Look.Tonal,
                            shape = groupShape(0, 2),
                        )
                        PillButton(
                            "Stop",
                            onClick = {
                                if (AppSettings.confirmStop(ctx)) stopAsk = r
                                else scope.launch { withContext(Dispatchers.IO) { Vd.stopAppAndDisplay(ctx, r.pkg) }; bump++ }
                            },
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
                            Text("Display #${d.id} · ${d.w}×${d.h}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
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
fun LaunchScreen(pkg: String, onBack: () -> Unit, onLaunched: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val label = remember(pkg) { Apps.label(ctx, pkg) }
    var landscape by remember(pkg) { mutableStateOf(Vd.presetOf(ctx, pkg) ?: Apps.list.firstOrNull { it.pkg == pkg }?.landscape ?: false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var warn by remember { mutableStateOf<String?>(null) }
    fun go() {
        busy = true; message = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { Launcher.launch(ctx, pkg, landscape) }
            busy = false
            if (r.endsWith("is running")) onLaunched() else message = r
        }
    }
    warn?.let { why ->
        AlertDialog(
            onDismissRequest = { warn = null },
            title = { Text("Launch $label?") },
            text = { Text("This is $why. Opening it on a hidden display can make the phone's screen, buttons or gestures act strangely, or close PocketScreen. Only go on if you're sure.") },
            confirmButton = { TextButton(onClick = { warn = null; go() }) { Text("Launch anyway") } },
            dismissButton = { TextButton(onClick = { warn = null }) { Text("Cancel") } },
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Row(Modifier.padding(top = 8.dp, start = 0.dp)) {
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
                "Portrait", onClick = { landscape = false }, modifier = Modifier.weight(1f),
                icon = if (!landscape) Icons.Default.Check else null,
                look = if (!landscape) Look.Filled else Look.Tonal, shape = groupShape(0, 2),
            )
            PillButton(
                "Landscape", onClick = { landscape = true }, modifier = Modifier.weight(1f),
                icon = if (landscape) Icons.Default.Check else null,
                look = if (landscape) Look.Filled else Look.Tonal, shape = groupShape(1, 2),
            )
        }
        Spacer(Modifier.height(28.dp))
        PillButton(
            if (busy) "Launching…" else "Launch",
            onClick = {
                // PocketScreen itself, a home screen or a core system app: ask first.
                scope.launch {
                    val why = withContext(Dispatchers.IO) { if (Vd.displayOf(pkg) == null) Vd.sensitiveReason(ctx, pkg) else null }
                    if (why == null) go() else warn = why
                }
            },
            modifier = Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow, enabled = !busy, big = true,
        )
        message?.let {
            Surface(shape = MaterialTheme.shapes.large, color = cs.errorContainer, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text(it, Modifier.padding(16.dp), color = cs.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
