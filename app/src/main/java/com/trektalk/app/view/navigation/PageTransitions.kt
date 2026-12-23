package com.trektalk.app.view.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.material3.MotionScheme
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.trek.view.navigation.TrekHome
import kotlin.reflect.KClass

/** The screens with a map. Android draws it apart from the rest of the app, so it cannot fade or move with a page. */
private val MapScreens = setOf(TrekHome::class, TrekDetails::class, NewArea::class)

private const val SLIDE_PART = 6

internal enum class PageChange { Tab, Page, WithMap }

internal fun pageChange(from: KClass<*>?, to: KClass<*>?): PageChange = when {
    from in MapScreens || to in MapScreens -> PageChange.WithMap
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
        PageChange.WithMap -> EnterTransition.None

        PageChange.Tab -> appear()

        PageChange.Page -> appear() + with(pages) {
            slideIntoContainer(SlideDirection.Start, motion.defaultSpatialSpec()) { it / SLIDE_PART }
        }
    }

    fun exit(pages: Pages): ExitTransition =
        if (pages.change() == PageChange.WithMap) ExitTransition.None else disappear()

    fun popEnter(pages: Pages): EnterTransition =
        if (pages.change() == PageChange.WithMap) EnterTransition.None else appear()

    fun popExit(pages: Pages): ExitTransition = when (pages.change()) {
        PageChange.WithMap -> ExitTransition.None

        PageChange.Tab -> disappear()

        PageChange.Page -> disappear() + with(pages) {
            slideOutOfContainer(SlideDirection.End, motion.defaultSpatialSpec()) { it / SLIDE_PART }
        }
    }

    /** While a finger swipes back, the page shrinks a little and shows the one below, which stands still. */
    fun swipeExit(pages: Pages): ExitTransition = if (pages.initialState.screen() in MapScreens) {
        ExitTransition.None
    } else {
        scaleOut(motion.defaultSpatialSpec(), targetScale = 0.95f) + disappear()
    }

    private fun appear() = fadeIn(motion.defaultEffectsSpec())

    private fun disappear() = fadeOut(motion.fastEffectsSpec())
}
