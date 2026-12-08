package io.github.alreadynoob.pocketscreen

import android.content.Context

/** Starts an app on its own hidden display. Runs the slow parts, so call it off the main thread. */
object Launcher {
    private val launching = HashSet<String>()

    /** Returns a short message for the person: what happened, or why nothing did. */
    fun launch(ctx: Context, pkg: String, landscape: Boolean): String {
        val app = ctx.applicationContext
        val label = Apps.label(app, pkg)
        synchronized(launching) { if (!launching.add(pkg)) return "$label is already launching" }
        try {
            if (Vd.service == null) return "Not connected to Shizuku yet"
            if (Vd.displayOf(pkg) != null) return "$label is already running"
            if (!Vd.supportsSecondaryDisplays()) return "This phone doesn't support apps on a second display"
            val id = Vd.freeDisplay(app, landscape, Vd.appCfg(app, pkg), Vd.refreshFor(app, pkg))
            if (id < 0) return "Couldn't create a display"
            Vd.log("Launch $pkg on #$id:\n" + Vd.launch(app, pkg, id))
            // Wait (up to ~3 s) for the app to be on the display. That is when the notification gets its count.
            var up = false
            for (i in 0 until 10) {
                Thread.sleep(300)
                if (Vd.tasks(id).any { it.second == pkg }) { up = true; break }
            }
            Vd.startHost(app, if (up) pkg else null)
            if (up) Vd.changed() else Vd.log(Vd.diagnose(pkg, id))
            Vd.syncAudio(app, pkg)
            return if (up) "$label is running" else "$label didn't open on the hidden display"
        } finally {
            synchronized(launching) { launching.remove(pkg) }
        }
    }
}
