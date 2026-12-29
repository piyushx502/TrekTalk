package com.trektalk.trek.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors

/**
 * After the question for the location, the ground of that page sinks away, and the map is under it. It is only drawn:
 * it takes no touch, screen readers do not know it, and it leaves out the place of SOS, which [sos] gives in the
 * window.
 * [wasAsked] is true once if the question was there before.
 */
@Composable
internal fun Modifier.sinkingGround(wasAsked: () -> Boolean, sos: () -> Rect): Modifier {
    val sunk = remember { Animatable(if (wasAsked()) 0f else 1f) }
    LaunchedEffect(Unit) { sunk.animateTo(1f, Flow.glideFor(Flow.LONGEST)) }
    val ground = LocalPageColors.current.ground
    val own = remember { arrayOf(Offset.Zero) }
    return onGloballyPositioned { own[0] = it.positionInRoot() }.drawWithContent {
        drawContent()
        val part = sunk.value
        if (part < 1f) {
            val free = sos().translate(-own[0])
            clipRect(free.left, free.top, free.right, free.bottom, ClipOp.Difference) {
                drawRect(ground, Offset(0f, size.height * part))
            }
        }
    }
}
