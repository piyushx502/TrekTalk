package com.trektalk.history.view.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.trektalk.design.components.GrowingPage
import com.trektalk.design.components.OpenCard
import com.trektalk.design.components.growth
import com.trektalk.history.view.screens.HistoryRoute
import com.trektalk.history.view.screens.TrekDetailsRoute
import kotlinx.serialization.Serializable

@Serializable
data object HistoryHome

@Serializable
data class TrekDetails(val trekId: Long)

/** The same page, opened from a record in Profile. It belongs to that tab, so that it stays marked. */
@Serializable
data class ProfileTrek(val trekId: Long)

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
            // Its card is gone from the list, so the page only fades.
            onDeleted = { card.forget(trekId) },
            onBack = {
                if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) dispatcher?.onBackPressed()
            },
        )
    }
    // There is no card here that it could grow out of. It comes like every other page of Profile.
    composable<ProfileTrek> { entry ->
        GrowingPage(ProfileTrek::class) {
            TrekDetailsRoute(entry.toRoute<ProfileTrek>().trekId, from = null, part = { 1f })
        }
    }
}
