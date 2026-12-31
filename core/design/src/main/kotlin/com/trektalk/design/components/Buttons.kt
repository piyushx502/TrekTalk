package com.trektalk.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.*

/** How far a key goes down. */
object KeyDepth {
    val main = 4.dp
}

/** The [edge] is the hard lower side of the key. A [border] is needed where the [face] is as light as the ground. */
@Immutable
data class KeyColors(val face: Color, val content: Color, val edge: Color, val border: Color? = null)

/** 1 while a key is held down. It goes down at once and comes up softly, without a bounce. */
@Composable
private fun keyTravel(isDown: Boolean): State<Float> = animateFloatAsState(
    if (isDown) 1f else 0f,
    if (isDown) tween(DOWN_MILLIS) else Flow.gather(),
    label = "key",
)

private const val DOWN_MILLIS = 60

/**
 * Draws a key: a face that goes down onto its hard edge. [travel] is read only while drawing. The key keeps its size,
 * so nothing around it moves.
 */
private fun Modifier.keyFace(shape: Shape, colors: KeyColors, depth: Dp, travel: () -> Float): Modifier = this
    .drawBehind {
        val face = Size(size.width, (size.height - depth.toPx()).coerceAtLeast(0f))
        translate(top = depth.toPx()) { drawOutline(shape.createOutline(face, layoutDirection, this), colors.edge) }
    }
    .padding(bottom = depth)
    .graphicsLayer { translationY = travel().coerceIn(0f, 1f) * depth.toPx() }
    .background(colors.face, shape)
    .then(if (colors.border != null) Modifier.border(Line.key, colors.border, shape) else Modifier)

/** A large key that goes down when it is pressed. */
@Composable
fun Key(
    onClick: () -> Unit, modifier: Modifier, shape: Shape, colors: KeyColors, depth: Dp, height: Dp,
    content: @Composable RowScope.() -> Unit,
) {
    val touches = remember { MutableInteractionSource() }
    val isDown by touches.collectIsPressedAsState()
    val travel = keyTravel(isDown)
    Row(
        modifier.clickable(touches, indication = null, role = Role.Button, onClick = onClick)
            .keyFace(shape, colors, depth, { travel.value })
            .clip(shape).indication(touches, ripple())
            .heightIn(min = height - depth).padding(horizontal = Space.l, vertical = Space.s),
        Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) { CompositionLocalProvider(LocalContentColor provides colors.content) { content() } }
}
