package com.trektalk.trek.view.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import com.trektalk.design.theme.Flow

/** While [isStill] is true, no touch reaches what is inside. */
internal fun Modifier.untouched(isStill: Boolean): Modifier = if (!isStill) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** What goes takes no touch any more, and screen readers do not find it. */
internal fun Modifier.leaving(isLeaving: Boolean): Modifier =
    if (isLeaving) clearAndSetSemantics { }.untouched(true) else this

/**
 * One content makes way for another, and the place takes its new size as [size] says. What goes cannot be used, and
 * what comes takes no touch until it is there, so that a second tap presses nothing.
 */
@Composable
internal fun <T> GuardedSwap(
    target: T, size: FiniteAnimationSpec<IntSize>, modifier: Modifier = Modifier, key: (T) -> Any? = { it },
    content: @Composable (T) -> Unit,
) = AnimatedContent(
    target, modifier,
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
