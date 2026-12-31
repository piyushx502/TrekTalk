package com.trektalk.design.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** While [isStill] is true, no touch reaches what is inside. */
fun Modifier.untouched(isStill: Boolean): Modifier = if (!isStill) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** What goes takes no touch any more, and screen readers do not find it. */
fun Modifier.leaving(isLeaving: Boolean): Modifier =
    if (isLeaving) clearAndSetSemantics { }.untouched(true) else this
