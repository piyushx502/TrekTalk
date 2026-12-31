package com.trektalk.trek.view.components

import androidx.compose.animation.*
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import com.trektalk.design.components.leaving
import com.trektalk.design.components.untouched
import com.trektalk.design.theme.Flow

/**
 * One content makes way for another, and the place takes its new size as [size] says. What goes cannot be used, and
 * what comes takes no touch until it is there, so that a second tap presses nothing.
 */
@Composable
internal fun <T> GuardedSwap(
    target: T, size: FiniteAnimationSpec<IntSize>, key: (T) -> Any? = { it }, content: @Composable (T) -> Unit,
) = AnimatedContent(
    target,
    transitionSpec = {
        fadeIn(Flow.open(delay = Flow.CHANGE)) togetherWith fadeOut(Flow.gather()) using
            SizeTransform(clip = false) { _, _ -> size }
    },
    contentKey = key, label = "swap",
) { shown ->
    val isLeaving = transition.targetState != EnterExitState.Visible
    val isComing = transition.currentState != EnterExitState.Visible
    Box(Modifier.leaving(isLeaving).untouched(isComing && !isLeaving)) { content(shown) }
}
