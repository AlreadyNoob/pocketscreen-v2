package io.github.alreadynoob.pocketscreen.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alreadynoob.pocketscreen.AppSettings
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** What the viewer's Compose parts show. The activity writes it; the composables read it. */
class ViewerState {
    var title by mutableStateOf("")
    var running by mutableStateOf("")
    var shape by mutableStateOf("")
    var inputError by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var kbOn by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var touch by mutableStateOf(true)
    var locked by mutableStateOf(false)
    var panelOpen by mutableStateOf(false)
    var cutLeft by mutableIntStateOf(0)
    var cutRight by mutableIntStateOf(0)
    /** Extra space the bar keeps clear of on the left and right (system bars, or a camera cutout that is really in its way). */
    var barL by mutableIntStateOf(0)
    var barR by mutableIntStateOf(0)
    /** Memory and CPU of the app, empty while "Show memory and CPU" is off. */
    var statMem by mutableStateOf("")
    var statCpu by mutableStateOf("")
    var showTaps by mutableStateOf(false)
    var macroOn by mutableStateOf(true)
    /** Where the floating buttons are in the window, so a back swipe that starts on them isn't taken for Back. */
    var floatLeft = 0
    var floatTop = 0
    var floatRight = 0
    var floatBottom = 0
}

class ViewerActs(
    val back: () -> Unit,
    val fullscreen: (Boolean) -> Unit,
    val keyboard: () -> Unit,
    val mute: () -> Unit,
    val touch: () -> Unit,
    val lock: () -> Unit,
    val taps: () -> Unit,
    val macro: () -> Unit,
)

@Composable
internal fun Chip(text: String, container: Color, content: Color) {
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/**
 * The slim bar above the display: back, the app's name, then full screen, keyboard and a menu. The chips (running time,
 * memory and CPU, warnings, shape) sit under the name in landscape; in portrait they get a row of their own across the
 * whole width and wrap onto more lines when needed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewerBar(st: ViewerState, a: ViewerActs) {
    var menu by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    // "Sound muted" and "Touch input off": a soft amber, so they differ from the green and grey chips without glaring.
    val warnBg = if (dark) Color(0xFF5C3B00) else Color(0xFFFFE0B2)
    val warnFg = if (dark) Color(0xFFFFD9A0) else Color(0xFF6D3F00)
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val density = LocalDensity.current
    val padL = 6.dp + with(density) { st.barL.toDp() }
    val padR = 6.dp + with(density) { st.barR.toDp() }
    val hasChips = st.inputError || st.running.isNotEmpty() || st.statMem.isNotEmpty() || st.muted || !st.touch || st.shape.isNotEmpty()
    val chips: @Composable () -> Unit = {
        if (st.inputError) Chip("Input problem", cs.errorContainer, cs.onErrorContainer)
        if (st.running.isNotEmpty()) Chip(st.running, cs.primaryContainer, cs.onPrimaryContainer)
        if (st.statMem.isNotEmpty()) {
            Chip(st.statMem, cs.primaryContainer, cs.onPrimaryContainer)
            Chip(st.statCpu, cs.primaryContainer, cs.onPrimaryContainer)
        }
        if (st.muted) Chip("Sound muted", warnBg, warnFg)
        if (!st.touch) Chip("Touch input off", warnBg, warnFg)
        if (st.shape.isNotEmpty()) Chip(st.shape, cs.surfaceContainerHighest, cs.onSurfaceVariant)
    }
    Surface(color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.height(if (portrait) 56.dp else 64.dp).padding(start = padL, end = padR), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = a.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the app list") }
                Column(Modifier.weight(1f).padding(horizontal = 6.dp), verticalArrangement = Arrangement.Center) {
                    Text(st.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!portrait) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                }
                IconButton(onClick = { a.fullscreen(true) }) { Icon(Icons.Default.Fullscreen, "Full screen") }
                IconButton(
                    onClick = a.keyboard,
                    colors = if (st.kbOn) IconButtonDefaults.filledTonalIconButtonColors() else IconButtonDefaults.iconButtonColors(),
                ) { Icon(Icons.Default.Keyboard, "Keyboard") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (st.muted) "Unmute audio" else "Mute audio") },
                            leadingIcon = { Icon(if (st.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, null) },
                            onClick = { menu = false; a.mute() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (st.touch) "Turn off touch input" else "Turn on touch input") },
                            leadingIcon = { Icon(Icons.Default.TouchApp, null) },
                            onClick = { menu = false; a.touch() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (st.locked) "Unlock floating buttons" else "Lock floating buttons") },
                            leadingIcon = { Icon(if (st.locked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                            onClick = { menu = false; a.lock() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (st.macroOn) "Hide macro" else "Show macro") },
                            leadingIcon = { Icon(if (st.macroOn) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) },
                            onClick = { menu = false; a.macro() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (st.showTaps) "Hide taps" else "Show taps") },
                            leadingIcon = { Icon(Icons.Default.TouchApp, null) },
                            onClick = { menu = false; a.taps() },
                        )
                    }
                }
            }
            if (portrait && hasChips) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(start = padL + 6.dp, end = padR + 6.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) { chips() }
            }
        }
    }
}

@Composable
private fun DialButton(icon: ImageVector, desc: String, size: Int, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp, modifier = Modifier.size(size.dp),
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, desc, Modifier.size((size * 0.5f).dp)) } }
}

/**
 * Full screen's floating controls: one small round button that can be dragged to any spot (and remembers it, per
 * orientation). Tapping it fans out the rest as a column of round buttons, towards whichever side has room.
 */
@Composable
fun ViewerFloating(st: ViewerState, a: ViewerActs) {
    if (!st.fullscreen) return
    val ctx = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val land = wPx > hPx
        val sizeDp = AppSettings.floatDp(ctx)
        val sizePx = with(density) { sizeDp.dp.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val gap = with(density) { 8.dp.toPx() }
        var right by remember(land) { mutableStateOf(AppSettings.bubbleRight(ctx, land)) }
        var fy by remember(land) { mutableFloatStateOf(AppSettings.bubbleY(ctx, land)) }
        var dragX by remember { mutableStateOf<Float?>(null) }
        var dragY by remember { mutableStateOf<Float?>(null) }
        var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var faded by remember { mutableStateOf(false) }

        val restX = if (right) wPx - sizePx - margin - st.cutRight else margin + st.cutLeft
        val maxY = (hPx - sizePx).coerceAtLeast(0f)
        val restY = (fy * maxY).coerceIn(0f, maxY)
        val x = dragX ?: restX
        val y = dragY ?: restY

        // Fades after it has been left alone for the time set in Settings.
        val secs = AppSettings.exitFadeSecs(ctx)
        LaunchedEffect(lastTouch, st.panelOpen, secs) {
            faded = false
            if (secs > 0 && !st.panelOpen) { delay(secs * 1000L); faded = true }
        }
        // An open panel closes by itself after a few seconds.
        LaunchedEffect(st.panelOpen, lastTouch) {
            if (st.panelOpen) { delay(6000); st.panelOpen = false }
        }
        val base = AppSettings.exitOpacity(ctx) / 100f
        val fadedTo = minOf(AppSettings.exitFadedOpacity(ctx), AppSettings.exitOpacity(ctx)) / 100f
        val alpha by animateFloatAsState(if (faded) fadedTo else base, tween(400), label = "bubble")

        val items = listOf(
            Triple(Icons.Default.FullscreenExit, "Leave full screen", false) to { a.fullscreen(false) },
            Triple(Icons.Default.Keyboard, "Keyboard", st.kbOn) to { a.keyboard() },
            Triple(if (st.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, "Mute", st.muted) to { a.mute() },
            Triple(Icons.Default.TouchApp, "Touch input", st.touch) to { a.touch() },
            Triple(if (st.locked) Icons.Default.Lock else Icons.Default.LockOpen, "Lock buttons", st.locked) to { a.lock() },
        )
        val dialH = items.size * (sizePx + gap)
        val down = y + sizePx + gap + dialH <= hPx // room below? else fan upwards

        Box(
            Modifier.fillMaxSize().alpha(alpha).onGloballyPositioned { c ->
                // The whole floating group (bubble and its column), for the back swipe check.
                val top = if (st.panelOpen && !down) y - dialH else y
                val bottom = if (st.panelOpen && down) y + sizePx + gap + dialH else y + sizePx
                st.floatLeft = x.roundToInt(); st.floatRight = (x + sizePx).roundToInt()
                st.floatTop = top.roundToInt(); st.floatBottom = bottom.roundToInt()
            },
        ) {
            val dialY = if (down) y + sizePx + gap else y - dialH
            AnimatedVisibility(
                visible = st.panelOpen,
                enter = fadeIn(tween(120)) + scaleIn(tween(160), initialScale = 0.6f),
                exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.6f),
                modifier = Modifier.offset { IntOffset(x.roundToInt(), dialY.roundToInt()) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(with(density) { gap.toDp() })) {
                    for ((spec, act) in items) {
                        val (icon, desc, on) = spec
                        DialButton(icon, desc, sizeDp, on) { lastTouch = System.currentTimeMillis(); act() }
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size(sizeDp.dp)
                    .pointerInput(Unit) { detectTapGestures(onPress = { lastTouch = System.currentTimeMillis() }, onTap = { st.panelOpen = !st.panelOpen }) }
                    .pointerInput(st.locked) {
                        if (st.locked) return@pointerInput
                        detectDragGestures(
                            onDragStart = { dragX = restX; dragY = restY; lastTouch = System.currentTimeMillis() },
                            onDrag = { change, amount ->
                                change.consume()
                                dragX = ((dragX ?: restX) + amount.x).coerceIn(st.cutLeft.toFloat(), (wPx - sizePx - st.cutRight).coerceAtLeast(0f))
                                dragY = ((dragY ?: restY) + amount.y).coerceIn(0f, maxY)
                            },
                            onDragEnd = {
                                val cx = (dragX ?: restX) + sizePx / 2f
                                right = cx > wPx / 2f
                                fy = ((dragY ?: restY) / maxOf(maxY, 1f)).coerceIn(0f, 1f)
                                AppSettings.setBubble(ctx, right, fy, land)
                                dragX = null; dragY = null
                            },
                            onDragCancel = { dragX = null; dragY = null },
                        )
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(if (st.panelOpen) Icons.Default.Close else Icons.Default.Tune, "Controls", Modifier.size((sizeDp * 0.5f).dp))
                }
            }
        }
    }
}
