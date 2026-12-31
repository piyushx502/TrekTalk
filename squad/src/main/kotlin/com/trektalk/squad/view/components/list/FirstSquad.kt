package com.trektalk.squad.view.components.list

import androidx.compose.animation.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.squad.view.components.Staying

/** With the first squad, the hills of the empty page sink and the list opens. */
@Composable
internal fun FirstSquad(isEmpty: Boolean, empty: @Composable () -> Unit, list: @Composable () -> Unit) =
    AnimatedContent(
        isEmpty, Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState) {
                EnterTransition.None togetherWith ExitTransition.None using null
            } else {
                val opens = expandVertically(Flow.glideFor(GLIDE_MILLIS), Alignment.Top) +
                    fadeIn(Flow.open(Flow.CHANGE))
                val sinks = slideOutVertically(Flow.glideFor<IntOffset>(GLIDE_MILLIS)) { it / 2 } +
                    fadeOut(Flow.gather())
                opens togetherWith sinks using null
            }
        },
        contentAlignment = Alignment.TopCenter, label = "first squad",
    ) { isFirst ->
        Staying(transition.targetState != EnterExitState.Visible, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), Alignment.TopCenter) { if (isFirst) empty() else list() }
        }
    }
