package com.trektalk.trek.view.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.growsFrom
import com.trektalk.design.theme.Flow
import com.trektalk.shared.domain.squad.Marker

/** About the size of the key with the squad's name, out of which the card grows. */
private val NameKey = DpSize(180.dp, 52.dp)
private val CardRound = 28.dp
private const val GROW_MILLIS = 510

/**
 * The [card] of a [person] grows out of the place of the [name] and goes back into it. Where this lies, nothing else
 * moves.
 */
@Composable
internal fun PersonSlot(person: Marker?, card: @Composable (Marker) -> Unit, name: @Composable () -> Unit) =
    AnimatedContent(
        person,
        transitionSpec = {
            fadeIn(Flow.open()) togetherWith fadeOut(Flow.gather(delay = Flow.CHANGE)) using
                SizeTransform(clip = false) { _, _ -> snap() }
        },
        contentKey = { it?.senderId },
        label = "person",
    ) { shown ->
        val part by transition.animateFloat({ tween(GROW_MILLIS, easing = LinearEasing) }, label = "grow") {
            if (it == EnterExitState.Visible) 1f else 0f
        }
        Box(Modifier.leaving(transition.targetState != EnterExitState.Visible)) {
            if (shown != null) {
                Box(Modifier.growsFrom(Alignment.TopStart, NameKey, CardRound) { part }) { card(shown) }
            } else {
                name()
            }
        }
    }
