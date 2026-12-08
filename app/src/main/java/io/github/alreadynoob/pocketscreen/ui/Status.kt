package io.github.alreadynoob.pocketscreen.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import io.github.alreadynoob.pocketscreen.Apps
import io.github.alreadynoob.pocketscreen.Vd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One app running on a hidden display. */
data class RunRow(val pkg: String, val label: String, val disp: Vd.Disp, val muted: Boolean, val session: String?)

/** What the Home screen shows: the state of Shizuku and the service, and what is running. */
data class Status(
    val shizukuRunning: Boolean = false,
    val permitted: Boolean = false,
    val connected: Boolean = false,
    val rows: List<RunRow> = emptyList(),
    val loaded: Boolean = false,
)

private fun read(ctx: Context): Status {
    val running = Vd.shizukuRunning()
    val permitted = Vd.permitted()
    if (permitted && Vd.service == null) Vd.connect(ctx)
    val connected = Vd.service != null
    var rows = emptyList<RunRow>()
    if (connected) {
        Vd.refreshInfo()
        rows = Vd.displays.flatMap { d ->
            Vd.tasks(d.id).map { (_, pkg) ->
                RunRow(pkg, Apps.label(ctx, pkg), d, Vd.isMuted(ctx, pkg), Vd.sessionText(ctx, pkg))
            }
        }
    }
    return Status(running, permitted, connected, rows, loaded = true)
}

/** Polls the state every couple of seconds. Change [bump] to refresh right away, for example after a tap. */
@Composable
fun rememberStatus(bump: Int): State<Status> {
    val ctx = LocalContext.current.applicationContext
    return produceState(Status(), bump) {
        while (true) {
            value = withContext(Dispatchers.IO) { read(ctx) }
            delay(2000)
        }
    }
}

/** The app's icon, loaded in the background. Null until it is ready. */
@Composable
fun rememberAppIcon(pkg: String): State<Bitmap?> {
    val ctx = LocalContext.current.applicationContext
    return produceState<Bitmap?>(null, pkg) {
        value = Apps.icon(ctx, pkg) { b -> value = b }
    }
}
