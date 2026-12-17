package io.github.alreadynoob.pocketscreen

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.alreadynoob.pocketscreen.ui.PocketTheme
import io.github.alreadynoob.pocketscreen.ui.ViewerActs
import io.github.alreadynoob.pocketscreen.ui.ViewerBar
import io.github.alreadynoob.pocketscreen.ui.ViewerFloating
import io.github.alreadynoob.pocketscreen.ui.ViewerState

/**
 * Live view of one hidden display (pass its id as the "display" extra). Touches go to the display, the phone's
 * keyboard (or a physical one) types straight into the focused app. The display itself is a plain SurfaceView, since
 * touches must reach it as they happen; the bar and the floating controls around it are Compose.
 */
class ViewerActivity : ComponentActivity(), SurfaceHolder.Callback, InputSink {
    companion object {
        const val EXTRA_DISPLAY = "display"
        const val EXTRA_PKG = "pkg"
    }

    private val st = ViewerState()
    private lateinit var sv: InputSurfaceView
    private lateinit var box: FrameLayout
    private lateinit var rootView: View
    private lateinit var barView: View
    private var displayId = -1
    private var dw = 720
    private var dh = 1280
    private var landscape = false
    @Volatile private var rot = 0
    private var displayLandscape = false
    private var turnWorks = true
    private var upright = false
    private var pw = 720 // the picture as it is shown: the display's size, or swapped when it is turned upright
    private var ph = 1280
    private var picSc: SurfaceControl? = null
    private var picSurface: Surface? = null
    private var insL = 0 // space the picture keeps clear of on the left and right (system bars, camera cutout)
    private var insR = 0
    private var pkgOnDisplay: String? = null
    private var suppressKb = false
    private var backControls = true
    private var taps: TapDots? = null
    private var macroUi: MacroUi? = null
    private var lastBack = 0L
    private var kbVisible = false
    private var startedHidden = false
    private var kbToggledByUser = false
    private var fsDecided = false
    private var edgeTracking = false
    private var edgeFired = false
    private var edgeStartX = 0f
    private var edgeStartY = 0f
    private var edgeFromLeft = false
    private val ui = Handler(Looper.getMainLooper())

    // Memory and CPU of the app on this display, read once a second while "Show memory and CPU" is on.
    private var statBusy = false
    private val statLoop = object : Runnable {
        override fun run() {
            val pk = pkgOnDisplay
            if (pk != null && AppSettings.showStats(this@ViewerActivity)) {
                if (!statBusy) {
                    statBusy = true
                    Thread {
                        try {
                            val s = Vd.appStats(listOf(pk))[pk]
                            ui.post { st.statMem = Vd.memText(s); st.statCpu = Vd.cpuText(s) }
                        } catch (_: Throwable) {
                        } finally { statBusy = false }
                    }.start()
                }
            } else if (st.statMem.isNotEmpty()) {
                st.statMem = ""
                st.statCpu = ""
            }
            ui.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun toast(s: String, long: Boolean = false) = Toast.makeText(this, s, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

    private val poll = object : Runnable {
        override fun run() {
            Thread {
                Vd.refreshInfo()
                val gone = Vd.display(displayId) == null
                val r = try { Vd.service?.rotation(displayId) ?: 0 } catch (_: Throwable) { 0 }
                ui.post {
                    if (gone) { leave(); return@post }
                    if (r != rot) turn(r)
                    val pk = pkgOnDisplay
                    if (pk != null) st.muted = Vd.isMuted(this@ViewerActivity, pk)
                    val t0 = if (pk != null) Vd.sessionStart(this@ViewerActivity, pk) else null
                    val running = if (t0 != null) {
                        val m = ((System.currentTimeMillis() - t0) / 60000L).coerceAtLeast(0)
                        "Running " + (if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m")
                    } else ""
                    val shape = (if (landscape) "Landscape" else "Portrait") + " ${dw}×${dh}" + (if (rot != 0) " (rotated ${rot * 90}°)" else "")
                    if (st.running != running) st.running = running
                    if (st.shape != shape) st.shape = shape
                    val err = Vd.inputError.isNotEmpty()
                    if (st.inputError != err) st.inputError = err
                }
            }.start()
            ui.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        displayId = intent.getIntExtra(EXTRA_DISPLAY, -1)
        st.fullscreen = savedInstanceState?.getBoolean("fs") ?: false
        fsDecided = savedInstanceState != null
        val d = Vd.display(displayId)
        if (Vd.service == null || d == null) {
            toast("That hidden display is gone.", long = true)
            finish()
            return
        }
        dw = d.w
        dh = d.h
        displayLandscape = d.landscape
        rot = try { Vd.service?.rotation(displayId) ?: 0 } catch (_: Throwable) { 0 }
        shape() // also matches the phone's orientation to what the display shows, so it fills the screen
        st.title = intent.getStringExtra(EXTRA_PKG)?.let { Apps.label(applicationContext, it) } ?: "Display #$displayId"

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        // A translucent window lets the display view punch its own hole in the same frame it draws, so the overlays
        // move with no stale dark rectangles behind them.
        window.setFormat(PixelFormat.TRANSLUCENT)

        backControls = AppSettings.backGesture(this)
        // Back gestures go to the app on the display (or are swallowed if turned off in Settings).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { sendBack() }
        })

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.BLACK)
        rootView = root
        // The keyboard takes its space off the bottom of the viewer, and the whole display is scaled down to fit in
        // what is left above it (see fit()).
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val ime = ins.getInsets(WindowInsetsCompat.Type.ime())
            val cut = ins.getInsets(WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.systemBars())
            val visible = ins.isVisible(WindowInsetsCompat.Type.ime())
            st.cutLeft = ins.displayCutout?.safeInsetLeft ?: 0
            st.cutRight = ins.displayCutout?.safeInsetRight ?: 0
            if (st.fullscreen) v.setPadding(0, 0, 0, ime.bottom)
            else v.setPadding(0, cut.top, 0, maxOf(cut.bottom, ime.bottom))
            sidesFor(ins)
            val was = kbVisible
            kbVisible = visible
            // Only on the shown -> hidden change, so a keyboard that is still opening isn't cancelled.
            if (was && !visible && ::sv.isInitialized && suppressKb) setEditor(false)
            st.kbOn = visible
            WindowInsetsCompat.CONSUMED
        }

        val acts = ViewerActs(
            back = { leave() },
            fullscreen = { on -> fsDecided = true; setFullscreen(on) },
            keyboard = { toggleKeyboard() },
            mute = { toggleMute() },
            touch = { toggleTouch() },
            lock = { toggleLock() },
            taps = { toggleTaps() },
            macro = { toggleMacro() },
        )
        val bar = ComposeView(this)
        bar.setContent { PocketTheme(Prefs.themeMode(this)) { ViewerBar(st, acts) } }
        barView = bar
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))

        box = FrameLayout(this)
        sv = InputSurfaceView(this)
        sv.setWillNotDraw(false)
        sv.sink = this
        suppressKb = AppSettings.suppressKeyboard(this)
        if (suppressKb) sv.editorAllowed = false
        box.addView(sv, FrameLayout.LayoutParams(1, 1, Gravity.LEFT or Gravity.CENTER_VERTICAL))
        st.showTaps = AppSettings.showTaps(this)
        taps = TapDots().also { box.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        val overlay = ComposeView(this)
        overlay.setContent { PocketTheme(Prefs.themeMode(this)) { ViewerFloating(st, acts) } }
        box.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        root.addView(box, LinearLayout.LayoutParams(-1, 0, 1f))
        box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit() }
        window.decorView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateGestureExclusion() }

        sv.holder.setFixedSize(pw, ph)
        sv.holder.addCallback(this)
        sv.setOnTouchListener { v, e -> onDisplayTouch(v, e) }

        setContentView(root)
        setFullscreen(st.fullscreen)
        immersive()
        sv.requestFocus()
        loadApp()
    }

    /** Turns "Show taps" on or off right away. It is the same switch as in Settings. */
    private fun toggleTaps() {
        st.showTaps = !st.showTaps
        AppSettings.setShowTaps(this, st.showTaps)
        if (!st.showTaps) taps?.clear()
    }

    /** "Show taps": a small circle under each finger on the display, and a ring that fades where it lifted. Never takes a touch itself. */
    private inner class TapDots : View(this@ViewerActivity) {
        private val d = resources.displayMetrics.density
        private val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL; color = android.graphics.Color.argb(80, 255, 255, 255)
        }
        private val ring = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = 2f * d; color = android.graphics.Color.WHITE
        }
        private val radius = 16f * d
        private val fingers = HashMap<Int, android.graphics.PointF>()
        private val rings = ArrayList<Triple<Float, Float, Long>>() // x, y, when it lifted

        fun track(e: MotionEvent, v: View) {
            val ox = v.left.toFloat()
            val oy = v.top.toFloat()
            val i = e.actionIndex
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                    fingers[e.getPointerId(i)] = android.graphics.PointF(e.getX(i) + ox, e.getY(i) + oy)
                MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) fingers[e.getPointerId(k)]?.set(e.getX(k) + ox, e.getY(k) + oy)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                    fingers.remove(e.getPointerId(i))?.let { rings.add(Triple(it.x, it.y, android.os.SystemClock.uptimeMillis())) }
                MotionEvent.ACTION_CANCEL -> {
                    for (p in fingers.values) rings.add(Triple(p.x, p.y, android.os.SystemClock.uptimeMillis()))
                    fingers.clear()
                }
            }
            invalidate()
        }

        fun clear() {
            fingers.clear()
            rings.clear()
            invalidate()
        }

        override fun onDraw(c: android.graphics.Canvas) {
            for (p in fingers.values) c.drawCircle(p.x, p.y, radius, fill)
            val now = android.os.SystemClock.uptimeMillis()
            val it = rings.iterator()
            while (it.hasNext()) {
                val r = it.next()
                val t = (now - r.third) / 250f
                if (t >= 1f) { it.remove(); continue }
                ring.alpha = (200 * (1f - t)).toInt()
                c.drawCircle(r.first, r.second, radius * (1f + 0.75f * t), ring)
            }
            if (rings.isNotEmpty()) postInvalidateOnAnimation()
        }
    }

    // ---- touch ----

    private fun onDisplayTouch(v: View, e: MotionEvent): Boolean {
        // While a macro is playing, your own touches on the display are ignored so they cannot clash with its taps.
        if (Macro.state(displayId) == Macro.PLAYING) return true
        // View-only: touches are swallowed. The "Touch input off" chip at the top says so.
        if (!st.touch) return true
        val masked = e.actionMasked
        val action = when (masked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> masked
            else -> return true
        }
        if (st.showTaps) taps?.track(e, v)
        // Every finger goes to the display, so multi-touch works.
        val n = e.pointerCount
        val ids = IntArray(n)
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        for (i in 0 until n) {
            ids[i] = e.getPointerId(i)
            val bx = (e.getX(i) * pw / v.width).coerceIn(0f, (pw - 1).toFloat())
            val by = (e.getY(i) * ph / v.height).coerceIn(0f, (ph - 1).toFloat())
            // A turned picture is already upright, so the view maps straight onto the display's logical size.
            // Otherwise: buffer coordinates -> the display's rotated (logical) coordinates.
            if (upright) { xs[i] = bx; ys[i] = by } else when (rot) {
                1 -> { xs[i] = by; ys[i] = dw - 1 - bx }
                3 -> { xs[i] = dh - 1 - by; ys[i] = bx }
                2 -> { xs[i] = dw - 1 - bx; ys[i] = dh - 1 - by }
                else -> { xs[i] = bx; ys[i] = by }
            }
        }
        // Android normally hands a view its touches once per frame, a frame late. Ask for them as they happen: that
        // is what makes a drag follow the finger closely.
        if (masked == MotionEvent.ACTION_DOWN) v.requestUnbufferedDispatch(e)
        try {
            Vd.service?.touchPointersAt(displayId, action, e.actionIndex, e.downTime, e.eventTime, ids, xs, ys)
        } catch (_: Throwable) {}
        return true
    }

    // ---- keyboard ----

    override fun text(s: String) {
        try { Vd.service?.typeText(displayId, s) } catch (_: Throwable) {}
    }

    override fun key(action: Int, code: Int, meta: Int) {
        try { Vd.service?.keyEvent(displayId, action, code, meta) } catch (_: Throwable) {}
    }

    /** With "suppress keyboard" on, the surface only counts as a text field while the user has the keyboard open. */
    private fun setEditor(on: Boolean) {
        if (!suppressKb || sv.editorAllowed == on) return
        sv.editorAllowed = on
        getSystemService(InputMethodManager::class.java).restartInput(sv)
    }

    /** Whether the keyboard is on screen right now, asked of the window itself: the remembered value can be stale. */
    private fun keyboardShowing(): Boolean {
        if (Build.VERSION.SDK_INT >= 30) {
            val ins = rootView.rootWindowInsets
            if (ins != null) return ins.isVisible(WindowInsets.Type.ime())
        }
        return kbVisible
    }

    private fun toggleKeyboard() {
        kbToggledByUser = true
        val imm = getSystemService(InputMethodManager::class.java)
        val showing = keyboardShowing()
        if (showing) {
            imm.hideSoftInputFromWindow(sv.windowToken, 0)
            setEditor(false)
            if (Build.VERSION.SDK_INT < 30) { kbVisible = false; st.kbOn = false }
        } else {
            // Ask what the app's text field wants from the keyboard first (off the main thread), then open it like that.
            Thread {
                val f = readField()
                ui.post {
                    if (isDestroyed) return@post
                    sv.field = f
                    Debug.write("viewer: app text field -> " + (f?.let { "inputType=0x${Integer.toHexString(it.inputType)} imeOptions=0x${Integer.toHexString(it.imeOptions)} newline=${it.enterIsNewline}" } ?: "not found, plain keys without suggestions"))
                    showKeyboard(imm, 0)
                }
            }.start()
            if (Build.VERSION.SDK_INT < 30) { kbVisible = true; st.kbOn = true }
        }
    }

    /** What the app on this display asked of the keyboard for its text field, read from the system. Null when not found. */
    private fun readField(): FieldInfo? {
        val pk = pkgOnDisplay ?: return null
        return try {
            val out = Vd.exec("dumpsys input_method | grep -E 'inputType=0x|packageName='")
            if (out.startsWith("ERR")) return null
            val typeRe = Regex("inputType=0x([0-9a-fA-F]+)")
            val optRe = Regex("imeOptions=0x([0-9a-fA-F]+)")
            val pkgRe = Regex("packageName=(\\S+)")
            var found: FieldInfo? = null
            var type = -1
            var opt = 0
            for (line in out.lineSequence()) {
                val t = typeRe.find(line)
                if (t != null) {
                    type = t.groupValues[1].toLong(16).toInt()
                    opt = optRe.find(line)?.groupValues?.get(1)?.toLong(16)?.toInt() ?: 0
                    continue
                }
                val n = pkgRe.find(line)?.groupValues?.get(1)
                if (n != null && type != -1 && n == pk) found = FieldInfo(type, opt)
                type = -1
            }
            if (found == null) Debug.write("viewer: no text field of $pk in the system's report: ${out.take(400).replace('\n', '|')}")
            found
        } catch (_: Throwable) { null }
    }

    /**
     * The keyboard only attaches to a view that was already a text editor when it took focus. The display is usually
     * focused before the button is tapped (any touch on it focuses it), so the focus is given up and taken back first,
     * and Android gets a moment to register that before the keyboard is asked for. If it still refuses, it is asked
     * again a moment later.
     */
    private fun showKeyboard(imm: InputMethodManager, attempt: Int) {
        if (attempt == 0) {
            setEditor(true)
            if (sv.hasFocus()) sv.clearFocus()
        }
        sv.requestFocus()
        imm.restartInput(sv)
        ui.post {
            val ok = imm.showSoftInput(sv, 0)
            if (Build.VERSION.SDK_INT >= 30) window.insetsController?.show(WindowInsets.Type.ime())
            if (!ok && attempt < 2) ui.postDelayed({ if (!keyboardShowing()) showKeyboard(imm, attempt + 1) }, 150)
        }
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(sv.windowToken, 0)
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.hide(WindowInsets.Type.ime())
    }

    // ---- leaving: only via the arrow ----

    private fun leave() {
        // Unsaved macro changes: ask first (Save / Discard / Keep editing), then come back here.
        if (macroUi?.confirmLeave { leave() } == true) return
        macroUi?.dismissAll()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    /** Back never closes the viewer; it is sent to the app on the display, or ignored if turned off. */
    private fun sendBack() {
        if (!backControls || !st.touch) return // with touch input off the app gets no Back either
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastBack < 200) return // the same gesture can arrive through two paths
        lastBack = now
        try { Vd.service?.key(displayId, KeyEvent.KEYCODE_BACK, 0) } catch (_: Throwable) {}
    }

    /**
     * Back from a swipe that starts at the left or right screen edge. The edges are excluded from the system gestures,
     * so Android never sees this swipe and has no reason to reveal the bars; the app gets the touches and recognises
     * the swipe itself. Nothing is swallowed up front: the touches still reach the display until the swipe turns out
     * to be a back swipe, at which point the display's touch is cancelled and Back is sent.
     */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (!backControls || !st.touch) return super.dispatchTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val w = resources.displayMetrics.widthPixels
                val zone = dp(32)
                edgeFired = false
                edgeTracking = (e.rawX <= zone || e.rawX >= w - zone) && !onFloating(e.rawX, e.rawY)
                edgeFromLeft = e.rawX <= zone
                edgeStartX = e.rawX
                edgeStartY = e.rawY
            }
            MotionEvent.ACTION_MOVE -> if (edgeTracking && !edgeFired && e.pointerCount == 1) {
                val dx = if (edgeFromLeft) e.rawX - edgeStartX else edgeStartX - e.rawX
                val dy = Math.abs(e.rawY - edgeStartY)
                if (dx > dp(40) && dx > dy) {
                    edgeFired = true
                    val cancel = MotionEvent.obtain(e)
                    cancel.action = MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    sendBack()
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> edgeTracking = false
        }
        val swallow = edgeFired
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            edgeTracking = false
            edgeFired = false
        }
        return if (swallow) true else super.dispatchTouchEvent(e)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) sendBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** True when a touch lands on the floating buttons, so a swipe that starts on them is not taken for Back. */
    private fun onFloating(x: Float, y: Float): Boolean {
        if (!st.fullscreen) return false
        val r = Rect(st.floatLeft, st.floatTop, st.floatRight, st.floatBottom)
        if (r.isEmpty) return false
        r.inset(-dp(12), -dp(12))
        return r.contains(x.toInt(), y.toInt())
    }

    // ---- full screen + edge gestures ----

    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val c = window.insetsController
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars())
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            immersive()
            if (!startedHidden) {
                // The display is a text editor so typing works, which makes Android want to pop the keyboard up when
                // the viewer opens. Keep it closed until the keyboard button is tapped.
                startedHidden = true
                hideKeyboard()
                ui.postDelayed({ if (!kbToggledByUser) hideKeyboard() }, 250)
            }
        }
    }

    /**
     * Excludes the full height of both side edges of the window from the system gestures. While the system bars are
     * hidden (sticky immersive) Android lifts its usual 200dp-per-edge cap, so the system back swipe never starts
     * here and has nothing to reveal the bars with. The bottom home zone cannot be excluded; swiping up from it is the
     * one way to bring the bars back.
     */
    private fun updateGestureExclusion() {
        if (Build.VERSION.SDK_INT < 29) return
        val v = window.decorView
        val w = v.width
        val h = v.height
        if (w <= 0 || h <= 0) return
        val edge = dp(48)
        v.systemGestureExclusionRects = listOf(Rect(0, 0, edge, h), Rect(w - edge, 0, w, h))
    }

    // ---- lifecycle ----

    override fun onResume() {
        super.onResume()
        ui.post(poll)
        ui.post(statLoop)
        // Coming back after a long time away: attach the surface again if it is already valid (the SurfaceView may
        // not be recreated), and reconnect the service if the system dropped it.
        if (::sv.isInitialized) {
            if (Vd.service == null) Vd.connect(this)
            val h = sv.holder
            if (h.surface?.isValid == true) surfaceCreated(h)
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean("fs", st.fullscreen)
    }

    override fun onPause() {
        ui.removeCallbacks(poll)
        ui.removeCallbacks(statLoop)
        super.onPause()
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        macroUi?.dismissAll()
        releasePicture()
        super.onDestroy()
    }

    private fun loadApp() {
        val id = displayId
        Thread {
            val pkg = intent.getStringExtra(EXTRA_PKG) ?: Vd.tasks(id).firstOrNull()?.second
            if (pkg != null) ui.post { st.title = Apps.label(applicationContext, pkg); applyPerApp(pkg) }
        }.start()
    }

    private fun applyPerApp(pkg: String) {
        pkgOnDisplay = pkg
        st.muted = Vd.isMuted(this, pkg)
        st.touch = AppSettings.touchInput(this, pkg)
        // The macro controls exist only for apps that have Macro switched on in their settings.
        st.macroOn = AppSettings.macroEnabled(this, pkg)
        if (macroUi == null && st.macroOn) makeMacroUi()
        if (!fsDecided) {
            fsDecided = true
            if (AppSettings.fullscreen(this, pkg)) setFullscreen(true)
        }
        backControls = AppSettings.effectiveBackGesture(this, pkg)
        suppressKb = AppSettings.effectiveSuppressKeyboard(this, pkg)
        if (::sv.isInitialized) sv.editorAllowed = !suppressKb || kbVisible
    }

    // ---- the buttons ----

    private fun toggleLock() {
        st.locked = !st.locked
        AppSettings.setUiLocked(this, st.locked)
        macroUi?.locked = st.locked
        toast(if (st.locked) "Floating buttons locked in place" else "Floating buttons unlocked")
    }

    private fun makeMacroUi() {
        macroUi = MacroUi(this, box, sv, { pkgOnDisplay }, { displayId }, { if (upright) Triple(pw, ph, 0) else Triple(dw, dh, rot) }).also { it.locked = st.locked }
    }

    /** Hides or shows the macro button. It is the same switch as the app's Macro setting, so it stays after the viewer closes. */
    private fun toggleMacro() {
        val pk = pkgOnDisplay ?: return toast("App not detected on this display yet")
        val want = !AppSettings.macroEnabled(this, pk)
        val mu = macroUi
        if (!want && mu != null) {
            if (mu.busy()) return toast("Stop the macro first")
            if (mu.confirmLeave { toggleMacro() }) return // unsaved changes: asked about first, then it comes back here
            mu.setShown(false)
        }
        AppSettings.setMacroEnabled(this, pk, want)
        st.macroOn = want
        if (want) { if (mu != null) mu.setShown(true) else makeMacroUi() }
    }

    /** Turns touch input on or off for this app. It is the same switch as the app's Touch input setting. */
    private fun toggleTouch() {
        val pk = pkgOnDisplay ?: return toast("App not detected on this display yet")
        val want = !st.touch
        AppSettings.setTouchInput(this, pk, want)
        st.touch = want
    }

    private fun toggleMute() {
        val pk = pkgOnDisplay ?: return toast("App not detected on this display yet")
        val want = !st.muted
        st.muted = want
        val app = applicationContext
        Thread { Vd.setMuted(app, pk, want) }.start()
    }

    /** Full screen: the display fills the window and a floating bubble opens the controls. */
    private fun setFullscreen(on: Boolean) {
        st.fullscreen = on
        barView.visibility = if (on) View.GONE else View.VISIBLE
        st.panelOpen = false
        rootView.requestApplyInsets()
        if (on) {
            val c = getSharedPreferences("hints", MODE_PRIVATE)
            if (!c.getBoolean("fs_hint", false)) {
                c.edit().putBoolean("fs_hint", true).apply()
                toast("Tap the bubble for the controls and to leave full screen.", long = true)
            }
        }
    }

    // ---- the picture ----

    /** The picture keeps the display's shape: it is scaled to fit the space and centered. */
    private fun fit() {
        val cw = box.width - insL - insR
        val ch = box.height
        if (cw <= 0 || ch <= 0) return
        val sc = minOf(cw.toFloat() / pw, ch.toFloat() / ph)
        val nw = (pw * sc).toInt()
        val nh = (ph * sc).toInt()
        // Centered on the screen, unless that would put it under the camera cutout: then it moves just clear of it.
        val x = ((box.width - nw) / 2).coerceIn(insL, maxOf(insL, box.width - insR - nw))
        val lp = sv.layoutParams as FrameLayout.LayoutParams
        if (lp.width != nw || lp.height != nh || lp.leftMargin != x) {
            lp.width = nw
            lp.height = nh
            lp.leftMargin = x
            sv.layoutParams = lp
        }
    }

    /**
     * The left and right edges. The whole window is no longer padded by the camera cutout (a cutout on one side used to
     * push the bar and the picture away from that edge). The picture keeps clear of it and is centered on the screen
     * when there is room. The bar only keeps clear where the cutout really is in the way: a camera in the middle of the
     * left edge, in landscape, doesn't touch a bar along the top.
     */
    private fun sidesFor(ins: WindowInsetsCompat) {
        if (st.fullscreen) { applySides(0, 0, 0, 0); return }
        val all = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val sys = ins.getInsets(WindowInsetsCompat.Type.systemBars())
        val cut = ins.getInsets(WindowInsetsCompat.Type.displayCutout())
        var barL = sys.left
        var barR = sys.right
        if (cut.left > 0 || cut.right > 0) {
            val w = window.decorView.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            val band = Rect(0, all.top, w, all.top + dp(64)) // where the bar is
            for (rc in ins.displayCutout?.boundingRects.orEmpty()) {
                if (!Rect.intersects(rc, band)) continue
                if (rc.centerX() < w / 2) barL = maxOf(barL, cut.left) else barR = maxOf(barR, cut.right)
            }
        }
        applySides(all.left, all.right, barL, barR)
    }

    private fun applySides(l: Int, r: Int, barL: Int, barR: Int) {
        insL = l
        insR = r
        if (st.barL != barL) st.barL = barL
        if (st.barR != barR) st.barR = barR
        if (::box.isInitialized && ::sv.isInitialized) fit()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // Without this the phone's screen can drop to a lower rate while it shows the viewer, which would hide the
        // display's higher refresh rate.
        requestPanelRate(holder)
        attach(holder)
    }

    /**
     * What the app on the display shows decides the phone's orientation and the picture's shape. A rotated display
     * (an app that insists on landscape on a portrait or square display, say) draws its content turned inside the
     * display's buffer, so landscape and portrait swap. A square display has no shape of its own: Android treats it
     * as portrait, so a rotated one is landscape.
     */
    private fun shape() {
        val odd = rot % 2 == 1
        landscape = when {
            dw != dh -> (dw > dh) != odd
            odd -> true
            else -> displayLandscape
        }
        val lockRot = AppSettings.lockRotation(this)
        val want = if (landscape) (if (lockRot) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
        else (if (lockRot) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT)
        if (want != requestedOrientation) requestedOrientation = want
        upright = rot != 0 && turnWorks && Build.VERSION.SDK_INT >= 33
        pw = if (upright && odd) dh else dw
        ph = if (upright && odd) dw else dh
    }

    /** The display's rotation changed. */
    private fun turn(newRot: Int) {
        rot = newRot
        shape()
        if (!::sv.isInitialized) return
        sv.holder.setFixedSize(pw, ph)
        fit()
        val h = sv.holder
        if (h.surface?.isValid == true) attach(h)
    }

    /** Gives the display a surface to draw on: the view's own, or one turned upright while the display is rotated. */
    private fun attach(holder: SurfaceHolder) {
        var target: Surface = holder.surface
        if (upright) {
            try { target = turnedSurface() } catch (t: Throwable) {
                Vd.log("turning the picture failed, showing it as it is: $t")
                turnWorks = false
                shape()
                sv.holder.setFixedSize(pw, ph)
                fit()
            }
        } else releasePicture()
        try {
            val r = Vd.service?.setSurface(displayId, target)
            if (r != null && r != "OK") {
                Vd.log("setSurface: $r")
                toast("Viewer failed, see the log", long = true)
            }
        } catch (t: Throwable) { Vd.log("setSurface: $t") }
    }

    /**
     * A layer of our own under the view, turned by the display's rotation so the content stands upright and fills
     * the view. The turn is done by the compositor, so nothing is copied.
     */
    @android.annotation.TargetApi(33)
    private fun turnedSurface(): Surface {
        releasePicture()
        val parent = sv.surfaceControl
        if (!parent.isValid) throw IllegalStateException("the view's surface isn't ready")
        val sc = SurfaceControl.Builder().setName("PocketScreen picture").setParent(parent).setBufferSize(dw, dh).build()
        val t = SurfaceControl.Transaction()
        t.setLayer(sc, 1)
        t.setVisibility(sc, true)
        t.apply()
        t.close()
        // The turn itself is done by the background service (a buffer transform set here would be reset with every
        // new frame, and the matrix call isn't open to apps): a quarter turn counter-clockwise for rotation 1,
        // clockwise for 3, half a turn for 2, moved back into the view's area.
        val r = try { Vd.service?.turnLayer(sc, dw, dh, rot) } catch (e: Throwable) { "ERR: $e" }
        if (r != "OK") { sc.release(); throw IllegalStateException(r ?: "no service") }
        picSc = sc
        return Surface(sc).also { picSurface = it }
    }

    @android.annotation.TargetApi(33)
    private fun releasePicture() {
        picSurface?.release()
        picSurface = null
        val sc = picSc ?: return
        picSc = null
        try {
            val t = SurfaceControl.Transaction()
            t.reparent(sc, null)
            t.apply()
            t.close()
        } catch (_: Throwable) {}
        sc.release()
    }

    /**
     * The hidden display is paced by the phone's own screen. While the viewer is open, ask for the screen's fastest
     * mode and vote for that frame rate on the picture, so touches are sampled more often and frames arrive sooner.
     */
    private fun requestPanelRate(holder: SurfaceHolder) {
        val hz = Vd.display(displayId)?.fps ?: 0 // 0 = Auto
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
        releasePicture()
    }
}
