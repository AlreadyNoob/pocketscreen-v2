package io.github.alreadynoob.pocketscreen.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import io.github.alreadynoob.pocketscreen.AppSettings
import io.github.alreadynoob.pocketscreen.Apps
import io.github.alreadynoob.pocketscreen.Vd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One app running on a hidden display. */
data class RunRow(
    val pkg: String, val label: String, val disp: Vd.Disp, val muted: Boolean, val session: String?,
    val taskId: Int = 0, val remaining: String? = null, val limits: String? = null, val freeze: Boolean = false, val shared: Boolean = false,
)

/** What the Home screen shows: the state of Shizuku and the service, and what is running. */
data class Status(
    val shizukuRunning: Boolean = false,
    val permitted: Boolean = false,
    val connected: Boolean = false,
    val rows: List<RunRow> = emptyList(),
    val empty: List<Vd.Disp> = emptyList(),
    /** Apps that closed on their own or were auto-stopped, with a Relaunch button. */
    val crashes: List<Vd.Crash> = emptyList(),
    val stops: List<Vd.AutoStop> = emptyList(),
    /** Quick launch: app and its orientation. */
    val presets: List<Pair<String, Boolean>> = emptyList(),
    val loaded: Boolean = false,
)

/** When each display was first seen with nothing on it. */
private val emptySince = HashMap<Int, Long>()

private fun read(ctx: Context): Status {
    // An app that was uninstalled while it was in Quick launch, had a timer or a session is forgotten.
    try { Vd.forgetMissing(ctx) } catch (_: Throwable) {}
    val running = Vd.shizukuRunning()
    val permitted = Vd.permitted()
    if (permitted && Vd.service == null) Vd.connect(ctx)
    val connected = Vd.service != null
    var rows = emptyList<RunRow>()
    var empty = emptyList<Vd.Disp>()
    if (connected) {
        Vd.refreshInfo()
        rows = Vd.displays.flatMap { d ->
            Vd.tasks(d.id).map { (taskId, pkg) ->
                RunRow(
                    pkg, Apps.label(ctx, pkg), d, Vd.isMuted(ctx, pkg), Vd.sessionText(ctx, pkg),
                    taskId, Vd.remainingText(ctx, pkg), Vd.limitsText(ctx, pkg), AppSettings.freezeWhenOff(ctx, pkg),
                )
            }
        }
        rows = rows.map { r -> r.copy(shared = rows.count { it.disp.id == r.disp.id } > 1) }
        // A display that has had nothing on it for a while is removed, so an app that was killed doesn't leave one behind.
        val now = System.currentTimeMillis()
        for (d in Vd.displays.toList()) {
            if (rows.any { it.disp.id == d.id }) { emptySince.remove(d.id); continue }
            val since = emptySince.getOrPut(d.id) { now }
            if (now - since > 30_000L) {
                emptySince.remove(d.id)
                Vd.log("Auto-removed unused display #${d.id}")
                Vd.releaseOnly(ctx, d.id)
            }
        }
        val ids = Vd.displays.map { it.id }.toSet()
        emptySince.keys.retainAll(ids)
        empty = Vd.displays.filter { d -> rows.none { it.disp.id == d.id } }
    }
    val crashes = try { Vd.crashes(ctx).filter { c -> rows.none { it.pkg == c.pkg } }.sortedByDescending { it.whenMs } } catch (_: Throwable) { emptyList() }
    val stops = try { Vd.autoStops(ctx).filter { a -> rows.none { it.pkg == a.pkg } }.sortedByDescending { it.whenMs } } catch (_: Throwable) { emptyList() }
    val presets = try { Vd.presets(ctx) } catch (_: Throwable) { emptyList() }
    return Status(running, permitted, connected, rows, empty, crashes, stops, presets, loaded = true)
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

/** Memory and CPU of each running app, refreshed every second. Null while "Show memory and CPU" is off. */
@Composable
fun rememberAppStats(pkgs: List<String>): State<Map<String, Vd.Stat>?> {
    val ctx = LocalContext.current.applicationContext
    return produceState<Map<String, Vd.Stat>?>(null, pkgs) {
        while (true) {
            value = if (!AppSettings.showStats(ctx) || pkgs.isEmpty()) null
            else withContext(Dispatchers.IO) { try { Vd.appStats(pkgs) } catch (_: Throwable) { emptyMap() } }
            delay(1000)
        }
    }
}
