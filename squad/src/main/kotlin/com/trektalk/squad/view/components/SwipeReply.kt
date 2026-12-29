package com.trektalk.squad.view.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.squad.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** So small is the arrow when it begins to grow. */
private const val SMALL = 0.3f

/** Pulled so far, a message is answered when it is let go. */
internal val ReplyPull = 64.dp

/** Farther it does not go. */
private val MostPull = 88.dp

/**
 * Pulling the [content] to the right, or to the left in a language written that way, answers it. Without [onReply] it
 * cannot be pulled. A screen reader has Reply in the options of the message. The movement only moves the drawing.
 */
@Composable
internal fun SwipeToReply(onReply: (() -> Unit)?, modifier: Modifier, content: @Composable () -> Unit) {
    var pull by remember { mutableFloatStateOf(0f) }
    val isPulled by remember { derivedStateOf { pull > 0f } }
    val reply by rememberUpdatedState(onReply)
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val back = remember { arrayOfNulls<Job>(1) }
    val canReply = onReply != null
    val gesture = if (!canReply) {
        Modifier
    } else {
        Modifier.pointerInput(way) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // A finger that goes up, down or the other way is left to the others.
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                    if (over * way > 0f) change.consume()
                } ?: return@awaitEachGesture
                back[0]?.cancel()
                val threshold = ReplyPull.toPx()
                var wasFelt = false
                val isLetGo = horizontalDrag(start.id) {
                    pull = (pull + it.positionChange().x * way).coerceIn(0f, MostPull.toPx())
                    it.consume()
                    if (!wasFelt && pull >= threshold) {
                        wasFelt = true
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                }
                if (isLetGo && pull >= threshold) reply?.invoke()
                back[0] = scope.launch {
                    animate(pull, 0f, animationSpec = Flow.glide(ReplyPull)) { value, _ -> pull = value }
                }
            }
        }
    }
    // The arrow grows in once the pull is far enough to answer.
    val isFar by remember(density) {
        derivedStateOf { pull >= with(density) { ReplyPull.toPx() } }
    }
    val arrow by animateFloatAsState(if (isFar) 1f else 0f, Flow.open(), label = "arrow")
    Box(modifier.then(gesture)) {
        if (isPulled) {
            Icon(
                painterResource(R.drawable.ic_chat_reply), null,
                Modifier.align(Alignment.CenterStart).size(24.dp)
                    .graphicsLayer {
                        alpha = arrow
                        scaleX = SMALL + (1 - SMALL) * arrow
                        scaleY = scaleX
                    },
                tint = LocalPageColors.current.content,
            )
        }
        Box(Modifier.graphicsLayer { translationX = pull * way }) { content() }
    }
}
