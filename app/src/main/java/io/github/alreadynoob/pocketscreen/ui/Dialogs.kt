package io.github.alreadynoob.pocketscreen.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.Updater
import io.github.alreadynoob.pocketscreen.Vd

/**
 * The size of a display: width, height (or "match my screen's shape") and DPI. Used for the default size in Settings and
 * for one app's own size. [onReset] puts it back to the default.
 */
@Composable
fun SizeDialog(
    title: String, note: String, initial: Vd.SizeCfg, resetLabel: String,
    onSave: (Vd.SizeCfg) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit,
) {
    var match by remember { mutableStateOf(initial.matchRatio) }
    var w by remember { mutableStateOf(initial.width.toString()) }
    var h by remember { mutableStateOf(initial.customH.toString()) }
    var dpi by remember { mutableStateOf(initial.dpi.toString()) }
    @Composable
    fun field(text: String, label: String, set: (String) -> Unit) = OutlinedTextField(
        value = text, onValueChange = { t -> if (t.length <= 4 && t.all { it.isDigit() }) set(t) },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().clickable { match = !match }.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Match my phone's screen shape", Modifier.weight(1f))
                    Switch(checked = match, onCheckedChange = null)
                }
                field(w, "Width (px, 240–2160)") { w = it }
                if (!match) field(h, "Height (px, 240–3840)") { h = it }
                field(dpi, "DPI (120–640)") { dpi = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(Vd.SizeCfg(
                    match,
                    (w.toIntOrNull() ?: initial.width).coerceIn(240, 2160),
                    (h.toIntOrNull() ?: initial.customH).coerceIn(240, 3840),
                    (dpi.toIntOrNull() ?: initial.dpi).coerceIn(120, 640),
                ))
            }) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                TextButton(onClick = onReset) { Text(resetLabel) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** "Update available": what is new, and a button that opens the release page. */
@Composable
fun UpdateDialog(r: Updater.Release, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val notes = r.notes.trim().lines().filter { it.isNotBlank() }.take(12).joinToString("\n")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update available") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("PocketScreen ${r.version} is out. You have ${Updater.currentVersion(ctx)}.")
                if (notes.isNotEmpty()) Text(notes, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(r.page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (_: Throwable) { Toast.makeText(ctx, "No browser found", Toast.LENGTH_SHORT).show() }
            }) { Text("Download") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } },
    )
}
