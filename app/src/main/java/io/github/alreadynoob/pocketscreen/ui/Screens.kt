package io.github.alreadynoob.pocketscreen.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import io.github.alreadynoob.pocketscreen.AppSettings
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.Apps
import io.github.alreadynoob.pocketscreen.Launcher
import io.github.alreadynoob.pocketscreen.Vd
import io.github.alreadynoob.pocketscreen.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

@Composable
private fun AppIcon(pkg: String, size: Int = 48) {
    val bmp by rememberAppIcon(pkg)
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size.dp))
    else Box(Modifier.size(size.dp).padding(2.dp).then(Modifier), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(size.dp)) {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val ctx = LocalContext.current.applicationContext
    val act = LocalContext.current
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
    Column(Modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(title = { Text("PocketScreen") })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (status.loaded && !(status.shizukuRunning && status.permitted && status.connected)) item {
                ConnectCard(status, onGrant = { Shizuku.requestPermission(100) }, onConnect = { Vd.connect(ctx, force = true); bump++ })
            }
            item { Text("Running now", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            if (status.loaded && status.rows.isEmpty()) item {
                Text(
                    if (status.connected) "Nothing is running. Pick an app in the Apps tab." else "Connect to Shizuku to run apps.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(status.rows, key = { it.pkg }) { r ->
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(r.pkg)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(r.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Display #${r.disp.id} · ${r.disp.w}×${r.disp.h}" + (r.session?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val sm = stats
                                if (sm != null) {
                                    val s = sm[r.pkg]
                                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Chip(Vd.memText(s), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                        Chip(Vd.cpuText(s), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            act.startActivity(Intent(act, ViewerActivity::class.java)
                                .putExtra(ViewerActivity.EXTRA_DISPLAY, r.disp.id).putExtra(ViewerActivity.EXTRA_PKG, r.pkg))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Open") }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                scope.launch { withContext(Dispatchers.IO) { Vd.setMuted(ctx, r.pkg, !r.muted) }; bump++ }
                            }, modifier = Modifier.weight(1f)) {
                                Icon(if (r.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, null, Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(if (r.muted) "Muted" else "Sound on")
                            }
                            OutlinedButton(onClick = {
                                if (AppSettings.confirmStop(ctx)) stopAsk = r
                                else scope.launch { withContext(Dispatchers.IO) { Vd.stopAppAndDisplay(ctx, r.pkg) }; bump++ }
                            }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Close, null, Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }
            // Displays with no app on them (an app that was killed leaves one behind until it is cleaned up).
            items(status.empty, key = { "empty${it.id}" }) { d ->
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Empty display", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Display #${d.id} · ${d.w}×${d.h}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                act.startActivity(Intent(act, ViewerActivity::class.java).putExtra(ViewerActivity.EXTRA_DISPLAY, d.id))
                            }, modifier = Modifier.weight(1f)) { Text("Open viewer") }
                            OutlinedButton(onClick = {
                                scope.launch { withContext(Dispatchers.IO) { Vd.destroyDisplay(ctx, d.id) }; bump++ }
                            }, modifier = Modifier.weight(1f)) { Text("Destroy") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectCard(s: Status, onGrant: () -> Unit, onConnect: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val (title, text) = when {
                !s.shizukuRunning -> "Shizuku isn't running" to "Start Shizuku (wireless debugging is enough), then come back."
                !s.permitted -> "Permission needed" to "PocketScreen needs Shizuku's permission to create hidden displays."
                else -> "Not connected" to "The service that controls the hidden displays isn't connected yet."
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            if (s.shizukuRunning && !s.permitted) Button(onClick = onGrant) { Text("Grant Shizuku permission") }
            else if (s.shizukuRunning) Button(onClick = onConnect) { Text("Connect service") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(onPick: (String) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    var ready by remember { mutableStateOf(Apps.ready) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Apps.load(ctx) { ready = true } }
    val list = remember(ready, query) {
        val q = query.trim().lowercase()
        Apps.list.filter { q.isEmpty() || it.key.contains(q) }
    }
    Column(Modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(title = { Text("Apps") })
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text("Search apps") },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            items(list, key = { it.pkg }) { a ->
                Row(Modifier.fillMaxWidth().clickable { onPick(a.pkg) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Launch") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, 64)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(label, style = MaterialTheme.typography.titleLarge)
                    Text("Opens on its own hidden display", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Orientation", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !landscape, onClick = { landscape = false }, label = { Text("Portrait") })
                FilterChip(selected = landscape, onClick = { landscape = true }, label = { Text("Landscape") })
            }
            Button(
                enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                onClick = {
                    // PocketScreen itself, a home screen or a core system app: ask first.
                    scope.launch {
                        val why = withContext(Dispatchers.IO) { if (Vd.displayOf(pkg) == null) Vd.sensitiveReason(ctx, pkg) else null }
                        if (why == null) go() else warn = why
                    }
                },
            ) { Text(if (busy) "Launching…" else "Launch") }
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
