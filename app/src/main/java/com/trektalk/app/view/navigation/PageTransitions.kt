package com.trektalk.app.view.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.material3.MotionScheme
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.trektalk.design.components.GROW_MILLIS
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekHome
import kotlin.reflect.KClass

/**
 * The screens with a map. Android draws it apart from the rest of the app, so it cannot fade or move with a page. Only
 * the map of a finished trek can, so it is missing here if it was opened from Profile. From History it moves by itself.
 */
private val MapScreens = setOf(TrekHome::class, TrekDetails::class, NewArea::class)

private const val SLIDE_PART = 6

internal enum class PageChange { Tab, Page, WithMap, Card }

/** A list, and the page that a card of it grows into. */
private val Cards = setOf(setOf(HistoryHome::class, TrekDetails::class), setOf(SquadHome::class, SquadChat::class))

internal fun pageChange(from: KClass<*>?, to: KClass<*>?): PageChange = when {
    // Before the others, because this map can move.
    setOf(from, to) in Cards -> PageChange.Card
    from in MapScreens || to in MapScreens -> PageChange.WithMap
    from == null || to == null -> PageChange.Tab
    tabOf(from) == tabOf(to) -> PageChange.Page
    else -> PageChange.Tab
}

private fun tabOf(screen: KClass<*>?) = BottomNavOptions.entries.find { screen in it.screens }

private val AllScreens = BottomNavOptions.entries.flatMap { it.screens }

private fun NavBackStackEntry.screen() = AllScreens.find { destination.hasRoute(it) }

private typealias Pages = AnimatedContentTransitionScope<NavBackStackEntry>

private fun Pages.change() = pageChange(initialState.screen(), targetState.screen())

/** How one screen makes way for another. Tabs only fade. A page comes from the end, and leaves the same way. */
internal class PageTransitions(private val motion: MotionScheme) {
    fun enter(pages: Pages): EnterTransition = when (pages.change()) {
        PageChange.WithMap, PageChange.Card -> EnterTransition.None

        PageChange.Tab -> appear()

        PageChange.Page -> appear() + with(pages) {
            slideIntoContainer(SlideDirection.Start, motion.defaultSpatialSpec()) { it / SLIDE_PART }
        }
    }

    fun exit(pages: Pages): ExitTransition = when (pages.change()) {
        PageChange.WithMap -> ExitTransition.None

        // The page moves by itself. The list stays below it until it covers everything.
        PageChange.Card -> fadeOut(tween(GROW_MILLIS, easing = { if (it < 1f) 0f else 1f }))

        else -> disappear()
    }

    fun popEnter(pages: Pages): EnterTransition =
        if (pages.change() in setOf(PageChange.WithMap, PageChange.Card)) EnterTransition.None else appear()

    fun popExit(pages: Pages): ExitTransition = when (pages.change()) {
        PageChange.WithMap, PageChange.Card -> ExitTransition.None

        PageChange.Tab -> disappear()

        PageChange.Page -> disappear() + with(pages) {
            slideOutOfContainer(SlideDirection.End, motion.defaultSpatialSpec()) { it / SLIDE_PART }
        }
    }

    /** While a finger swipes back, the page shrinks a little and shows the one below, which stands still. */
    fun swipeExit(pages: Pages): ExitTransition = if (
        pages.initialState.screen() in MapScreens || pages.change() == PageChange.Card
    ) {
        ExitTransition.None
    } else {
        scaleOut(motion.defaultSpatialSpec(), targetScale = 0.95f) + disappear()
    }

    private fun appear() = fadeIn(motion.defaultEffectsSpec())

    private fun disappear() = fadeOut(motion.fastEffectsSpec())
}
