package io.github.alreadynoob.pocketscreen.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Building blocks for the look of the app, following Material 3 Expressive: big rounded shapes, bold type,
 * tonal color, connected button groups and springy motion.
 */

/** Presses squash the element a little and let it spring back, so taps feel physical. */
@Composable
fun Modifier.springPress(source: InteractionSource, pressed: Float = 0.96f): Modifier {
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) pressed else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
}

/** The corner shape of item [i] of [n] in a connected group: the ends are fully round, the joins stay tight. */
fun groupShape(i: Int, n: Int, outer: Dp = 28.dp, inner: Dp = 6.dp, vertical: Boolean = false): Shape {
    val first = i == 0
    val last = i == n - 1
    return if (vertical) {
        RoundedCornerShape(
            topStart = if (first) outer else inner, topEnd = if (first) outer else inner,
            bottomStart = if (last) outer else inner, bottomEnd = if (last) outer else inner,
        )
    } else {
        RoundedCornerShape(
            topStart = if (first) outer else inner, bottomStart = if (first) outer else inner,
            topEnd = if (last) outer else inner, bottomEnd = if (last) outer else inner,
        )
    }
}

enum class Look { Filled, Tonal, Outlined, Danger, Warn }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    look: Look = Look.Filled,
    enabled: Boolean = true,
    big: Boolean = false,
    shape: Shape = CircleShape,
) {
    val src = remember { MutableInteractionSource() }
    val cs = MaterialTheme.colorScheme
    val m = modifier.height(if (big) 64.dp else 52.dp).springPress(src)
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, null, Modifier.size(if (big) 24.dp else 20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = if (big) 18.sp else 16.sp), maxLines = 1)
    }
    when (look) {
        Look.Filled -> Button(onClick = onClick, modifier = m, enabled = enabled, shape = shape, interactionSource = src, content = content)
        Look.Tonal -> FilledTonalButton(onClick = onClick, modifier = m, enabled = enabled, shape = shape, interactionSource = src, content = content)
        Look.Outlined -> OutlinedButton(onClick = onClick, modifier = m, enabled = enabled, shape = shape, interactionSource = src, content = content)
        Look.Danger -> FilledTonalButton(
            onClick = onClick, modifier = m, enabled = enabled, shape = shape, interactionSource = src,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer),
            content = content,
        )
        Look.Warn -> FilledTonalButton(
            onClick = onClick, modifier = m, enabled = enabled, shape = shape, interactionSource = src,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.tertiaryContainer, contentColor = cs.onTertiaryContainer),
            content = content,
        )
    }
}

/** A rounded square with an icon in it, used for status and section icons. */
@Composable
fun IconTile(icon: ImageVector, container: Color, content: Color, size: Dp = 48.dp, radius: Dp = 16.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(radius)).background(container), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = content, modifier = Modifier.size(size / 2))
    }
}

/** The big title at the top of a screen. It scrolls away with the content. */
@Composable
fun Hero(title: String, sub: String? = null, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            if (!sub.isNullOrEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (trailing != null) trailing()
    }
}
