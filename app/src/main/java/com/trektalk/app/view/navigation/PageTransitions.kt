package com.trektalk.app.view.navigation

import androidx.compose.animation.*
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.trektalk.design.components.GROW_MILLIS
import com.trektalk.design.components.GrownPages
import com.trektalk.design.components.PagesOverMap
import com.trektalk.design.theme.Flow
import com.trektalk.history.view.navigation.*
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.profile.view.navigation.*
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.*
import kotlin.reflect.KClass

/**
 * The screens with a map. Android draws it apart from the rest of the app, so it cannot fade or move with a page. Only
 * the map of a finished trek can, so it is missing here if it was opened from Profile. From History it moves by itself.
 * The map of the Trek tab stands still while [PagesOverTrek] glide over it.
 */
private val MapScreens = setOf(TrekHome::class, TrekDetails::class, NewArea::class)

/** Remembers where a finger came down, for the page that it opens. */
internal class TappedPlaces {
    private var tap: Offset? = null
    private var at = 0L

    val grown = GrownPages()

    /** For the page that only scales, because it is built in another feature. */
    var origin = TransformOrigin.Center
        private set

    /** Whether the page on its way in comes from another tab, so that a page with SOS can move what is below SOS. */
    var isFromTab = false

    /** The same for a page that comes from the map. */
    var isFromTrek = false

    fun tapped(place: Offset, width: Int, height: Int) {
        tap = place
        origin = TransformOrigin(place.x / width, place.y / height)
        at = System.nanoTime()
    }

    /** Without a tap just before, as with a keyboard, the page grows out of the middle. */
    fun opens(page: KClass<*>) {
        val isFresh = System.nanoTime() - at < FRESH_NANOS
        grown.from(page, tap?.takeIf { isFresh })
        if (!isFresh) origin = TransformOrigin.Center
        tap = null
    }
}

private const val FRESH_NANOS = 1_000_000_000L
private const val SEED = 0.2f

/** The pages that grow by themselves. None of them has SOS. */
internal val GrowingPages = setOf(
    Statistics::class, Settings::class, About::class, Privacy::class, ProfileCheck::class, OfflineMapsHome::class,
    ProfileTrek::class,
)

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

/** The way of the mark in the bar, which the pages of two tabs take too. */
internal fun tabDirection(from: KClass<*>?, to: KClass<*>?): SlideDirection? {
    val old = tabOf(from)
    val new = tabOf(to)
    return when {
        old == null || new == null || old == new -> null
        new > old -> SlideDirection.Start
        else -> SlideDirection.End
    }
}

/** These have SOS, which is in its place at once. It never slides. */
internal fun hasSos(screen: KClass<*>?): Boolean = screen == SquadHome::class || screen == SquadChat::class

/** The page that goes may slide only if SOS is on neither side, or it could cover SOS for longer. */
internal fun slideAwayDirection(from: KClass<*>?, to: KClass<*>?): SlideDirection? =
    tabDirection(from, to)?.takeUnless { hasSos(from) || hasSos(to) }

/** The pages that glide over the map of the Trek tab. Squad only goes like that: when it comes, its list glides in. */
internal val PagesOverTrek = GrowingPages + setOf(SquadHome::class, HistoryHome::class, ProfileHome::class)

private val AllScreens = BottomNavOptions.entries.flatMap { it.screens }

private fun NavBackStackEntry.screen() = AllScreens.find { destination.hasRoute(it) }

private typealias Pages = AnimatedContentTransitionScope<NavBackStackEntry>

private fun Pages.change() = pageChange(initialState.screen(), targetState.screen())

/**
 * How one screen makes way for another. Tabs slide sideways like the mark in the bar, across the [width]. A page grows
 * out of the place that was tapped, or out of the middle, and goes back the same way.
 */
internal class PageTransitions(
    private val motion: MotionScheme, private val width: Dp, private val places: TappedPlaces,
    private val overMap: PagesOverMap,
) {
    private fun setOverMap(pages: Pages) {
        val from = pages.initialState.screen()
        val to = pages.targetState.screen()
        overMap.coming = to.takeIf { from == TrekHome::class && it in PagesOverTrek && !hasSos(it) }
        overMap.going = from.takeIf { to == TrekHome::class && it in PagesOverTrek }
        // After Trek come the other tabs. Only a finger that slides round leads to Profile on the other side.
        overMap.side = if (overMap.isRound()) -1 else 1
        places.isFromTrek = from == TrekHome::class
    }

    fun enter(pages: Pages): EnterTransition {
        val change = pages.change()
        val to = pages.targetState.screen()
        setOverMap(pages)
        places.isFromTab = change == PageChange.Tab
        places.grown.closing = null
        places.grown.opening = to.takeIf { change == PageChange.Page }
        return when (change) {
            PageChange.WithMap, PageChange.Card -> EnterTransition.None

            PageChange.Tab -> slideIn(pages)

            PageChange.Page -> if (to in GrowingPages) {
                EnterTransition.None
            } else {
                appear() + scaleIn(Flow.glide(width), SEED, places.origin)
            }
        }
    }

    fun exit(pages: Pages): ExitTransition = when (pages.change()) {
        // The map stands still below the page that glides over it.
        PageChange.WithMap -> {
            setOverMap(pages)
            if (overMap.coming != null) stay(Flow.time(width)) else ExitTransition.None
        }

        // The page moves by itself. The list stays below it until it covers everything.
        PageChange.Card -> stay(GROW_MILLIS)

        PageChange.Tab -> slideAway(pages)

        PageChange.Page -> if (pages.targetState.screen() in GrowingPages) stay(Flow.LONGEST) else disappear()
    }

    fun popEnter(pages: Pages): EnterTransition {
        val change = pages.change()
        setOverMap(pages)
        places.isFromTab = change == PageChange.Tab
        places.grown.opening = null
        return when (change) {
            PageChange.WithMap, PageChange.Card -> EnterTransition.None

            PageChange.Tab -> slideIn(pages)

            PageChange.Page -> if (goesBack(pages)) EnterTransition.None else appear()
        }
    }

    fun popExit(pages: Pages): ExitTransition {
        val isGrown = goesBack(pages)
        setOverMap(pages)
        places.grown.closing = pages.initialState.screen().takeIf { isGrown }
        return when (pages.change()) {
            PageChange.WithMap, PageChange.Card -> ExitTransition.None

            PageChange.Tab -> slideAway(pages)

            PageChange.Page -> if (isGrown) {
                ExitTransition.None
            } else {
                disappear() + scaleOut(Flow.glide(width), SEED, places.origin)
            }
        }
    }

    /** Whether a grown page goes back into its place. */
    private fun goesBack(pages: Pages) =
        pages.change() == PageChange.Page && pages.initialState.screen() in GrowingPages

    /** The page below stays as it is until the new one covers it. */
    private fun stay(millis: Int) = fadeOut(tween(millis, easing = { if (it < 1f) 0f else 1f }))

    private fun slideIn(pages: Pages): EnterTransition {
        val to = pages.targetState.screen()
        return tabDirection(pages.initialState.screen(), to)?.takeUnless { hasSos(to) }
            ?.let { pages.slideIntoContainer(it, Flow.glide(width)) } ?: appear()
    }

    private fun slideAway(pages: Pages): ExitTransition =
        slideAwayDirection(pages.initialState.screen(), pages.targetState.screen())
            ?.let { pages.slideOutOfContainer(it, Flow.glide(width)) } ?: disappear()

    /** While a finger swipes back, the page shrinks a little and shows the one below, which stands still. */
    fun swipeExit(pages: Pages): ExitTransition {
        overMap.going = null
        // A grown page follows the finger back into its place.
        val isGrown = goesBack(pages)
        places.grown.closing = pages.initialState.screen().takeIf { isGrown }
        val stands = isGrown || pages.initialState.screen() in MapScreens || pages.change() == PageChange.Card
        return if (stands) {
            ExitTransition.None
        } else {
            scaleOut(motion.defaultSpatialSpec(), targetScale = 0.95f) + disappear()
        }
    }

    private fun appear() = fadeIn(motion.defaultEffectsSpec())

    private fun disappear() = fadeOut(motion.fastEffectsSpec())
}
