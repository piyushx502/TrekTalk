package com.trektalk.app.view.navigation

import android.app.Application
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.*
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import com.trektalk.design.components.*
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekHome
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val Map = Color.Green
private val Page = Color.Blue
private val Sos = Color.Red

/** The real ways between the tabs, with a plain page for each. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w400dp-h800dp-mdpi")
class OverMapTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var pages: NavHostController
    private var isRound = false
    private var sos by mutableStateOf<IntRect?>(null)
    private val touched = mutableListOf<String>()

    /** The middle of SOS. */
    private val onSos = Offset(340f, 60f)

    private fun show(direction: LayoutDirection = LayoutDirection.Ltr) {
        rule.setContent {
            TrekTalkTheme {
                CompositionLocalProvider(LocalLayoutDirection provides direction) { Pages() }
            }
        }
        rule.mainClock.autoAdvance = false
    }

    @Composable
    private fun Pages() {
        pages = rememberNavController()
        val over = remember { PagesOverMap({ isRound }) { sos } }
        val motion = MaterialTheme.motionScheme
        val ways = remember { PageTransitions(motion, 400.dp, TappedPlaces(), over) }
        CompositionLocalProvider(LocalPagesOverMap provides over) {
            NavHost(
                pages, TrekHome, enterTransition = { ways.enter(this) }, exitTransition = { ways.exit(this) },
                popEnterTransition = { ways.popEnter(this) }, popExitTransition = { ways.popExit(this) },
            ) {
                composable<TrekHome> {
                    Box(
                        Modifier.fillMaxSize().leaving(transition.targetState == EnterExitState.PostExit)
                            .background(Map).clickable { touched += "map" },
                    ) {
                        Box(
                            Modifier.align(AbsoluteAlignment.TopRight).absolutePadding(top = 30.dp, right = 20.dp)
                                .size(80.dp, 60.dp)
                                .onGloballyPositioned { sos = IntRect(it.positionInWindow().round(), it.size) }
                                .background(Sos, CircleShape).clickable { touched += "SOS" },
                        )
                    }
                }
                composable<SquadHome> { OverMap(SquadHome::class) { Plain() } }
                composable<HistoryHome> { OverMap(HistoryHome::class) { Plain() } }
                composable<ProfileHome> { OverMap(ProfileHome::class) { Plain() } }
            }
        }
    }

    @Composable
    private fun Plain() = Box(Modifier.fillMaxSize().background(Page).clickable { touched += "page" })

    /** Opens the [tab] and stops the clock at this [part] of the way. */
    private fun go(tab: BottomNavOptions, part: Float = 2f) {
        rule.runOnUiThread { pages.open(tab) }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy((Flow.time(400.dp) * part).toLong())
    }

    private fun colors(places: List<Offset>): List<Color> {
        val picture = rule.onRoot().captureToImage().toPixelMap()
        return places.map { picture[it.x.toInt(), it.y.toInt()] }
    }

    private val left = Offset(60f, 400f)
    private val right = Offset(340f, 400f)

    private fun tap(place: Offset) {
        rule.onRoot().performTouchInput { click(place) }
        rule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun `sliding round, Profile goes with the finger and uncovers the map`() {
        show()
        go(BottomNavOptions.Profile)
        assertEquals(listOf(Page, Page, Page), colors(listOf(left, right, onSos)))
        isRound = true
        go(BottomNavOptions.Trek, part = 0.5f)
        assertEquals(listOf(Page, Map, Sos), colors(listOf(left, right, onSos)))
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(Map, Map, Sos), colors(listOf(left, right, onSos)))
    }

    @Test
    fun `sliding back, Profile comes over the map from the other side`() {
        show()
        isRound = true
        go(BottomNavOptions.Profile, part = 0.5f)
        assertEquals(listOf(Page, Map), colors(listOf(left, right)))
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(Page, Page, Page), colors(listOf(left, right, onSos)))
    }

    @Test
    fun `after a tap, pages go and come on the side of their tab`() {
        show()
        for (tab in listOf(BottomNavOptions.History, BottomNavOptions.Profile)) {
            go(tab, part = 0.5f)
            assertEquals("$tab comes", listOf(Map, Page), colors(listOf(left, right)))
            rule.mainClock.advanceTimeBy(1_000)
            go(BottomNavOptions.Trek, part = 0.5f)
            assertEquals("$tab goes", listOf(Map, Page, Sos), colors(listOf(left, right, onSos)))
            rule.mainClock.advanceTimeBy(1_000)
        }
        go(BottomNavOptions.Squad)
        go(BottomNavOptions.Trek, part = 0.5f)
        assertEquals("Squad goes", listOf(Map, Page, Sos), colors(listOf(left, right, onSos)))
    }

    @Test
    fun `from right to left it is mirrored`() {
        show(LayoutDirection.Rtl)
        go(BottomNavOptions.Profile, part = 0.5f)
        assertEquals(listOf(Page, Map), colors(listOf(left, right)))
        rule.mainClock.advanceTimeBy(1_000)
        isRound = true
        go(BottomNavOptions.Trek, part = 0.5f)
        assertEquals(listOf(Map, Page, Sos), colors(listOf(left, right, onSos)))
    }

    @Test
    fun `SOS is seen and can be touched from the first moment of the way`() {
        show()
        for (tab in listOf(BottomNavOptions.Squad, BottomNavOptions.History, BottomNavOptions.Profile)) {
            go(tab)
            touched.clear()
            go(BottomNavOptions.Trek, part = 0f)
            assertEquals("$tab", listOf(Page, Page, Sos), colors(listOf(left, right, onSos)))
            tap(onSos)
            assertEquals("$tab", listOf("SOS"), touched)
            rule.mainClock.advanceTimeBy(2_000)
        }
    }

    @Test
    fun `the page that goes takes no touch, and nothing below it either`() {
        show()
        go(BottomNavOptions.Profile)
        go(BottomNavOptions.Trek, part = 0.5f)
        tap(right)
        assertEquals(emptyList<String>(), touched)
        tap(left)
        assertEquals(listOf("map"), touched)
    }

    @Test
    fun `SOS on the map cannot be held any more once another page comes`() {
        show()
        isRound = true
        go(BottomNavOptions.Profile, part = 0.3f)
        tap(onSos)
        assertEquals(emptyList<String>(), touched)
    }

    @Test
    fun `another tab halfway ends at that tab`() {
        show()
        go(BottomNavOptions.Profile, part = 0.5f)
        go(BottomNavOptions.Trek, part = 0.2f)
        go(BottomNavOptions.History)
        assertEquals(listOf(Page, Page, Page), colors(listOf(left, right, onSos)))
        go(BottomNavOptions.Trek)
        assertEquals(listOf(Map, Map, Sos), colors(listOf(left, right, onSos)))
    }
}
