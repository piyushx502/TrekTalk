package com.trektalk.squad.view.components.chat

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.*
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
    val pull = remember { mutableFloatStateOf(0f) }
    val isPulled by remember { derivedStateOf { pull.floatValue > 0f } }
    val density = LocalDensity.current
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    // The arrow grows in once the pull is far enough to answer.
    val isFar by remember(density) {
        derivedStateOf { pull.floatValue >= with(density) { ReplyPull.toPx() } }
    }
    val arrow by animateFloatAsState(if (isFar) 1f else 0f, Flow.open(), label = "arrow")
    Box(modifier.pulled(pull, way, onReply)) {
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
        Box(Modifier.graphicsLayer { translationX = pull.floatValue * way }) { content() }
    }
}

/** Follows a finger to the side, which is [way]. Let go far enough, it answers. Then the message glides back. */
@Composable
private fun Modifier.pulled(pull: MutableFloatState, way: Float, onReply: (() -> Unit)?): Modifier {
    val reply by rememberUpdatedState(onReply)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val back = remember { Ref<Job>() }
    if (onReply == null) return this
    return pointerInput(way) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // A finger that goes up, down or the other way is left to the others.
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                if (over * way > 0f) change.consume()
            } ?: return@awaitEachGesture
            back.value?.cancel()
            val threshold = ReplyPull.toPx()
            var wasFelt = false
            val isLetGo = horizontalDrag(start.id) {
                pull.floatValue = (pull.floatValue + it.positionChange().x * way).coerceIn(0f, MostPull.toPx())
                it.consume()
                if (!wasFelt && pull.floatValue >= threshold) {
                    wasFelt = true
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
            }
            if (isLetGo && pull.floatValue >= threshold) reply?.invoke()
            back.value = scope.launch {
                animate(pull.floatValue, 0f, animationSpec = Flow.glide(ReplyPull)) { now, _ -> pull.floatValue = now }
            }
        }
    }
}
