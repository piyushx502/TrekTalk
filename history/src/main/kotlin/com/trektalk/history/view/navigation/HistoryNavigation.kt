package com.trektalk.history.view.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.trektalk.history.view.components.GROW_MILLIS
import com.trektalk.history.view.components.OpenCard
import com.trektalk.history.view.screens.HistoryRoute
import com.trektalk.history.view.screens.TrekDetailsRoute
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

@Serializable
data object HistoryHome

@Serializable
data class TrekDetails(val trekId: Long)

/** The same page, opened from a record in Profile. It belongs to that tab, so that it stays marked. */
@Serializable
data class ProfileTrek(val trekId: Long)

/** If the card of a page is not known, the page only fades. */
private const val FADE_MILLIS = 200

/** [isTabOpen] tells whether the next screen still belongs to History. Another tab is there at once. */
fun NavGraphBuilder.historyScreens(
    card: OpenCard, onOpen: (Long) -> Unit, onStart: () -> Unit, isTabOpen: () -> Boolean,
) {
    composable<HistoryHome> { entry ->
        // A second tap comes while the first one already opens a trek.
        HistoryRoute(card, { if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onOpen(it) }, onStart)
    }
    composable<TrekDetails> { entry ->
        val trekId = entry.toRoute<TrekDetails>().trekId
        val part = growth(card, trekId, isTabOpen)
        val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        TrekDetailsRoute(
            trekId,
            from = card.placeOf(trekId),
            part = part,
            onBack = {
                if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) dispatcher?.onBackPressed()
            },
        )
    }
    // There is no card here that it could grow out of. It comes like every other page.
    composable<ProfileTrek> { TrekDetailsRoute(it.toRoute<ProfileTrek>().trekId, from = null, part = { 1f }) }
}

/**
 * How far the page has grown out of its card, from 0 to 1. It belongs to the change of the screens, so a finger that
 * swipes back moves it too.
 */
@Composable
private fun AnimatedContentScope.growth(card: OpenCard, trekId: Long, isTabOpen: () -> Boolean): () -> Float {
    val wasTapped = remember { card.isOpening && card.isFor(trekId) }
    var hasArrived by remember { mutableStateOf(false) }
    val part = transition.animateFloat(
        transitionSpec = {
            val moves = if (initialState == EnterExitState.PreEnter) wasTapped else isTabOpen()
            when {
                !moves -> snap()
                card.isFor(trekId) -> tween(GROW_MILLIS, easing = LinearEasing)
                else -> tween(FADE_MILLIS, easing = LinearEasing)
            }
        },
        label = "page",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    DisposableEffect(card, part) {
        if (card.isFor(trekId)) card.follow(part)
        onDispose { card.left(part) }
    }
    LaunchedEffect(part) {
        snapshotFlow { part.value }.first { it >= 1f }
        hasArrived = true
        card.arrived()
    }
    return { if (wasTapped || hasArrived) part.value else 1f }
}
