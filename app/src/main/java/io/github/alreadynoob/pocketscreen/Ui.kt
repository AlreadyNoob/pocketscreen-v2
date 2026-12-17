package io.github.alreadynoob.pocketscreen

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.Toast

/** Small helpers for the macro panel and its icon buttons, which are drawn with plain views over the display. */
object Ui {
    private var lastToast: Toast? = null

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()
    fun dpf(ctx: Context, v: Float): Float = v * ctx.resources.displayMetrics.density

    fun shape(color: Int, radius: Float, stroke: Int = 0, strokeW: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.setCornerRadius(radius)
        if (strokeW > 0) g.setStroke(strokeW, stroke)
        return g
    }

    /** Shows a toast that replaces the one still on screen instead of queueing behind it. */
    fun toast(ctx: Context, text: CharSequence, long: Boolean = false) {
        val app = ctx.applicationContext
        val show = Runnable {
            lastToast?.cancel()
            lastToast = Toast.makeText(app, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT)
            lastToast?.show()
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) show.run()
        else android.os.Handler(android.os.Looper.getMainLooper()).post(show)
    }
}
