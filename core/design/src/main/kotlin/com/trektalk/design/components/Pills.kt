package com.trektalk.design.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

private const val PRESSED = 0.14f

/** Like Talk, what is pressed changes its [ground] a little towards its [content]. Nothing flashes over it. */
@Composable
fun InteractionSource.pressedGround(ground: Color, content: Color = LocalPageColors.current.content): Color {
    val isDown by collectIsPressedAsState()
    // It is there at once and goes softly.
    val pressed by animateFloatAsState(if (isDown) 1f else 0f, if (isDown) snap() else Flow.gather(), label = "press")
    return lerp(ground, content, PRESSED * pressed)
}

/** A button on a [ground] of its own. */
@Composable
fun Modifier.pressedGently(
    ground: Color, shape: Shape, enabled: Boolean = true, content: Color = LocalPageColors.current.content,
    onClick: () -> Unit,
): Modifier {
    val touches = remember { MutableInteractionSource() }
    return clickable(touches, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .background(touches.pressedGround(ground, content), shape)
}

/**
 * The main action of a page in the new look. It is round at its ends like the floating tabs. A quiet one is for the
 * other choice beside it. [description] is what a screen reader says instead of the [text].
 */
@Composable
fun PillButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null,
    isQuiet: Boolean = false, enabled: Boolean = true, description: String? = null,
) {
    val page = LocalPageColors.current
    val ground = if (isQuiet || !enabled) page.tile else page.key
    val sign = when {
        !enabled -> page.quiet
        isQuiet -> page.content
        else -> page.onKey
    }
    Row(
        modifier.semantics { if (description != null) contentDescription = description }
            .pressedGently(ground, CircleShape, enabled, sign, onClick)
            .heightIn(min = TouchSize.button).padding(horizontal = Space.xxl, vertical = Space.s),
        Arrangement.spacedBy(Space.m, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = sign)
        Text(
            text,
            modifier = if (description != null) Modifier.clearAndSetSemantics { } else Modifier,
            color = sign,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** A sign that lies on a map, in the shape of Talk. */
@Composable
fun PillSign(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    Box(
        modifier.size(52.dp).semantics { contentDescription = description }
            .pressedGently(page.card, RoundedCornerShape(20.dp), onClick = onClick),
        Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(26.dp), tint = page.content) }
}
