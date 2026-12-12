package io.github.alreadynoob.pocketscreen

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Shows a hidden display and sends your touches to it. A plain view (a SurfaceView cannot live inside Compose
 * without extra layers, and touches must reach the display as they happen), with a slim bar on top.
 */
class ViewerActivity : Activity(), SurfaceHolder.Callback {
    companion object {
        const val EXTRA_DISPLAY = "display"
        const val EXTRA_PKG = "pkg"
    }

    private var displayId = -1
    private var dw = 1
    private var dh = 1
    @Volatile private var rot = 0
    private lateinit var box: FrameLayout
    private lateinit var sv: SurfaceView
    private val ui = Handler(Looper.getMainLooper())
    private var alive = true

    /** The display's rotation changes when the app turns; touches have to be mapped through it. */
    private val rotationPoll = object : Runnable {
        override fun run() {
            if (!alive) return
            Thread { try { Vd.service?.rotation(displayId)?.let { if (it in 0..3) rot = it } } catch (_: Throwable) {} }.start()
            ui.postDelayed(this, 700)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        displayId = intent.getIntExtra(EXTRA_DISPLAY, -1)
        val d = Vd.displays.firstOrNull { it.id == displayId }
        if (d == null) { finish(); return }
        dw = d.w
        dh = d.h
        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        requestedOrientation = if (dw > dh) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        fun pill(label: String, onClick: () -> Unit) = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { onClick() }
        }
        val title = TextView(this).apply {
            text = if (pkg.isEmpty()) "Display #$displayId" else Apps.label(applicationContext, pkg)
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            maxLines = 1
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.rgb(24, 24, 24))
            addView(pill("✕  Close") { finish() }, LinearLayout.LayoutParams(-2, -1))
            addView(title, LinearLayout.LayoutParams(0, -1, 1f))
            addView(pill("◀  Back") { try { Vd.service?.key(displayId, KeyEvent.KEYCODE_BACK, 0) } catch (_: Throwable) {} }, LinearLayout.LayoutParams(-2, -1))
        }
        sv = SurfaceView(this).apply {
            holder.addCallback(this@ViewerActivity)
            setOnTouchListener { v, e -> onDisplayTouch(v, e) }
        }
        box = FrameLayout(this)
        box.addView(sv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(bar, LinearLayout.LayoutParams(-1, dp(48)))
            addView(box, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        // Keep clear of a camera cutout.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val c = insets.getInsets(WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.systemBars())
            v.setPadding(c.left, c.top, c.right, c.bottom)
            insets
        }
        setContentView(root)
        ui.post(rotationPoll)
    }

    /** The picture keeps the display's shape: it is scaled to fit the space and centered. */
    private fun fit() {
        val cw = box.width
        val ch = box.height
        if (cw <= 0 || ch <= 0) return
        val sc = minOf(cw.toFloat() / dw, ch.toFloat() / dh)
        val nw = (dw * sc).toInt()
        val nh = (dh * sc).toInt()
        val lp = sv.layoutParams
        if (lp.width != nw || lp.height != nh) {
            lp.width = nw
            lp.height = nh
            sv.layoutParams = lp
        }
    }

    private fun onDisplayTouch(v: View, e: MotionEvent): Boolean {
        val masked = e.actionMasked
        val action = when (masked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> masked
            else -> return true
        }
        // Every finger goes to the display, so multi-touch works.
        val n = e.pointerCount
        val ids = IntArray(n)
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        for (i in 0 until n) {
            ids[i] = e.getPointerId(i)
            val bx = (e.getX(i) * dw / v.width).coerceIn(0f, (dw - 1).toFloat())
            val by = (e.getY(i) * dh / v.height).coerceIn(0f, (dh - 1).toFloat())
            // buffer coordinates -> the display's rotated (logical) coordinates
            when (rot) {
                1 -> { xs[i] = by; ys[i] = dw - 1 - bx }
                3 -> { xs[i] = dh - 1 - by; ys[i] = bx }
                2 -> { xs[i] = dw - 1 - bx; ys[i] = dh - 1 - by }
                else -> { xs[i] = bx; ys[i] = by }
            }
        }
        // Android normally hands a view its touches once per frame, a frame late. Ask for them as they happen,
        // which is what makes a drag follow the finger closely.
        if (masked == MotionEvent.ACTION_DOWN) v.requestUnbufferedDispatch(e)
        try {
            Vd.service?.touchPointersAt(displayId, action, e.actionIndex, e.downTime, e.eventTime, ids, xs, ys)
        } catch (_: Throwable) {}
        return true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val c = WindowInsetsControllerCompat(window, window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onResume() {
        super.onResume()
        val h = sv.holder
        if (h.surface?.isValid == true) surfaceCreated(h)
    }

    override fun onDestroy() {
        alive = false
        ui.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        requestPanelRate(holder)
        try {
            val r = Vd.service?.setSurface(displayId, holder.surface)
            if (r != null && r != "OK") Debug.write("viewer: setSurface: $r")
        } catch (t: Throwable) { Debug.write("viewer: setSurface: $t") }
    }

    /**
     * The hidden display is paced by the phone's own screen. While the viewer is open, ask for the screen's fastest
     * mode and vote for that frame rate on the picture, so touches are sampled more often and frames arrive sooner.
     */
    private fun requestPanelRate(holder: SurfaceHolder) {
        val hz = Vd.displays.firstOrNull { it.id == displayId }?.fps ?: 0 // 0 = Auto
        var fastest = 0f
        try {
            @Suppress("DEPRECATION")
            val disp = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
            if (disp != null) {
                val cur = disp.mode
                val best = disp.supportedModes
                    .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                    .maxByOrNull { it.refreshRate }
                if (best != null) {
                    fastest = best.refreshRate
                    val lp = window.attributes
                    lp.preferredDisplayModeId = best.modeId
                    lp.preferredRefreshRate = best.refreshRate
                    window.attributes = lp
                }
            }
        } catch (t: Throwable) { Debug.write("viewer: screen mode request failed: $t") }
        val vote = if (hz > 0) hz.toFloat() else fastest
        if (vote <= 0f) return
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                holder.surface.setFrameRate(vote, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    android.view.Surface.CHANGE_FRAME_RATE_ALWAYS)
            } else if (Build.VERSION.SDK_INT >= 30) {
                holder.surface.setFrameRate(vote, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        } catch (t: Throwable) { Debug.write("viewer: setFrameRate failed: $t") }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        try { Vd.service?.clearSurface(displayId) } catch (_: Throwable) {}
    }
}
