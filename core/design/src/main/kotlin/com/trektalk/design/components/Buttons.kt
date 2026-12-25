package com.trektalk.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

/** How far a key goes down. */
object KeyDepth {
    val main = 4.dp
    val small = 2.dp
}

/** The [edge] is the hard lower side of the key. A [border] is needed where the [face] is as light as the ground. */
@Immutable
data class KeyColors(val face: Color, val content: Color, val edge: Color, val border: Color? = null)

/** 1 while a key is held down. It goes down at once and comes up a little softer. */
@Composable
fun keyTravel(isDown: Boolean): State<Float> = animateFloatAsState(
    if (isDown) 1f else 0f,
    if (isDown) tween(DOWN_MILLIS) else spring(dampingRatio = 0.7f, stiffness = 900f),
    label = "key",
)

private const val DOWN_MILLIS = 60

/**
 * Draws a key: a face that goes down onto its hard edge. [travel] is read only while drawing. The key keeps its size,
 * so nothing around it moves.
 */
fun Modifier.keyFace(shape: Shape, colors: KeyColors, depth: Dp, travel: () -> Float): Modifier = this
    .drawBehind {
        val face = Size(size.width, (size.height - depth.toPx()).coerceAtLeast(0f))
        translate(top = depth.toPx()) { drawOutline(shape.createOutline(face, layoutDirection, this), colors.edge) }
    }
    .padding(bottom = depth)
    .graphicsLayer { translationY = travel().coerceIn(0f, 1f) * depth.toPx() }
    .background(colors.face, shape)
    .then(if (colors.border != null) Modifier.border(Line.key, colors.border, shape) else Modifier)

/**
 * Everything that is pressed looks like this. A key that cannot be pressed has no edge and lies flat.
 * [description] is for screen readers, if the content alone does not say what the key does.
 */
@Composable
fun Key(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    colors: KeyColors,
    depth: Dp = KeyDepth.small,
    height: Dp = TouchSize.least,
    enabled: Boolean = true,
    description: String? = null,
    padding: PaddingValues = PaddingValues(horizontal = Space.l, vertical = Space.s),
    content: @Composable RowScope.() -> Unit,
) {
    val deck = LocalDeckColors.current
    val touches = remember { MutableInteractionSource() }
    val isDown by touches.collectIsPressedAsState()
    val travel = keyTravel(isDown)
    val shown = if (enabled) colors else KeyColors(Color.Transparent, deck.quietContent, Color.Transparent, deck.line)
    Row(
        modifier
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .clickable(touches, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .keyFace(shape, shown, depth, { travel.value })
            .clip(shape).indication(touches, ripple())
            .heightIn(min = height - depth).padding(padding),
        Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) { CompositionLocalProvider(LocalContentColor provides shown.content) { content() } }
}
