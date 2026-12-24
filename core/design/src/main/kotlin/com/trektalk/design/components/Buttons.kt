package com.trektalk.design.components

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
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

object KeyDefaults {
    @Composable
    fun main() = LocalDeckColors.current.run { KeyColors(key, onKey, keyEdge) }

    @Composable
    fun pale() = LocalDeckColors.current.run { KeyColors(paleKey, onPaleKey, paleKeyEdge, paleKeyEdge) }

    @Composable
    fun live() = LocalDeckColors.current.run { KeyColors(live, onLive, liveEdge) }
}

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
    colors: KeyColors = KeyDefaults.pale(),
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

@Composable
private fun RowScope.Label(text: String, @DrawableRes icon: Int?, style: TextStyle, isDescribed: Boolean) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp))
    // A description replaces the text. Screen readers would otherwise read both.
    val spoken = if (isDescribed) Modifier.clearAndSetSemantics { } else Modifier
    Text(text, Modifier.weight(1f, fill = false).then(spoken), style = style, textAlign = TextAlign.Center)
}

private fun Modifier.keyWidth(isWide: Boolean) =
    if (isWide) widthIn(max = MaxWidth.action).fillMaxWidth() else this

/** The one main action of a screen. Its [shape] says what kind of action it is, see [KeyShape]. */
@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    isWide: Boolean = true,
    description: String? = null,
    shape: Shape = MaterialTheme.shapes.medium,
) = Key(
    onClick, modifier.keyWidth(isWide), shape, KeyDefaults.main(),
    depth = if (isWide) KeyDepth.main else KeyDepth.small,
    height = if (isWide) TouchSize.mainButton else TouchSize.least,
    enabled = enabled, description = description,
    padding = PaddingValues(horizontal = if (isWide) Space.xl else Space.l, vertical = Space.s),
) {
    val type = MaterialTheme.typography
    Label(text, icon, if (isWide) type.titleLarge else type.labelLarge, description != null)
}

/** The second choice, and every smaller key. */
@Composable
fun SecondButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    isWide: Boolean = true,
    description: String? = null,
    shape: Shape = MaterialTheme.shapes.medium,
) = Key(
    onClick, modifier.keyWidth(isWide), shape,
    depth = if (isWide) KeyDepth.main else KeyDepth.small,
    height = if (isWide) TouchSize.button else TouchSize.least,
    enabled = enabled, description = description,
) { Label(text, icon, MaterialTheme.typography.labelLarge, description != null) }

/** The third choice. It is underlined, because without an edge it would not look like something to touch. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    description: String? = null,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
) = TextButton(
    onClick = onClick,
    modifier = modifier.heightIn(min = TouchSize.least)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    enabled = enabled,
    shape = MaterialTheme.shapes.extraSmall,
    colors = colors,
    contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.s),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
        val style = MaterialTheme.typography.labelLarge.copy(textDecoration = TextDecoration.Underline)
        Label(text, icon, style, description != null)
    }
}

@Composable
fun IconAction(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = IconButton(onClick, modifier.size(TouchSize.least), enabled) {
    Icon(painterResource(icon), description)
}

/** A key with a sign instead of words, on the map or beside a row. */
@Composable
fun MapButton(
    @DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
) = Key(onClick, modifier.size(TouchSize.button), description = description, padding = PaddingValues(0.dp)) {
    Box(Modifier.size(24.dp), Alignment.Center) { Icon(painterResource(icon), null) }
}
