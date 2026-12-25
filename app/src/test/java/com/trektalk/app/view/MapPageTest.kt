package com.trektalk.app.view

import android.app.Activity
import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.CLOCK_SHADE
import com.trektalk.app.view.components.PhoneBars
import com.trektalk.app.view.components.behindClock
import com.trektalk.app.view.components.edgesAroundSos
import com.trektalk.design.components.LocalBarHeight
import com.trektalk.design.components.MapAndSheet
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.panelWidth
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.trek.view.navigation.TrekHome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val CLOCK = 24
private const val UPRIGHT = "w390dp-h844dp-mdpi"
private const val SIDEWAYS = "w844dp-h390dp-land-mdpi"
private const val SMALL = "w320dp-h480dp-mdpi"
private const val TABLET = "w800dp-h1256dp-mdpi"
private const val HOLD_LONGER = "Hold SOS for 5 seconds to send an SOS to all your squads"

/** A phone whose clock takes [height] pixels, also after something about its bars has changed. */
internal fun Activity.showClock(height: Int) {
    val bars = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, height, 0, 0)).build()
    val content = findViewById<View>(android.R.id.content)
    ViewCompat.setOnApplyWindowInsetsListener(content) { _, _ -> bars }
    ViewCompat.dispatchApplyWindowInsets(content, bars)
}

/** The frame around a page with a map: behind the clock, below a red bar, and never in the way of SOS. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = UPRIGHT)
class MapPageTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var redBar by mutableStateOf(false)
    private var isMapShown by mutableStateOf(true)
    private var isDark by mutableStateOf(false)
    private var isOnMap by mutableStateOf(true)
    private var nav: NavHostController? = null
    private var sos: IntRect? = null
    private var ground = Color.Unspecified
    private val messages = SnackbarHostState()
    private val touched = mutableListOf<String>()

    private fun show(look: String = UPRIGHT, font: Float = 1f, isRtl: Boolean = false, message: String? = null) {
        RuntimeEnvironment.setQualifiers(look)
        RuntimeEnvironment.setFontScale(font)
        rule.activityRule.scenario.recreate()
        rule.setContent {
            val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                PhoneBars(isDark)
                TrekTalkTheme(isDark) { App(font) }
            }
            LaunchedEffect(message) {
                message?.let { messages.showSnackbar(it, duration = SnackbarDuration.Indefinite) }
            }
        }
        rule.runOnUiThread { rule.activity.showClock(CLOCK) }
        rule.waitForIdle()
    }

    @Composable
    private fun App(font: Float) {
        ground = LocalPageColors.current.ground
        var place by remember { mutableStateOf<IntRect?>(null) }
        AppFrame(
            messages,
            sosBars = { if (redBar) RedBar() },
            tabs = { areBeside ->
                val bar = Modifier.testTag("tabs").statusBarsPadding().clickable { touched += "tabs" }
                Box(if (areBeside) bar.width(114.dp).fillMaxHeight() else bar.fillMaxWidth().height(117.dp))
            },
            messageEdges = { edgesAroundSos(place, it) },
            isMapOnTop = isOnMap && isMapShown,
        ) {
            val controller = rememberNavController().also { nav = it }
            // Slow, so that both pages can be seen together for a while.
            NavHost(
                controller, HistoryHome,
                enterTransition = { fadeIn(tween(400, easing = LinearEasing)) },
                exitTransition = { fadeOut(tween(400, easing = LinearEasing)) },
            ) {
                composable<HistoryHome> { Box(Modifier.fillMaxSize().statusBarsPadding().testTag("history")) }
                composable<TrekHome> {
                    Box(Modifier.behindClock(), propagateMinConstraints = true) {
                        MapPage(font > 1f) {
                            place = it
                            sos = it
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { if (isOnMap) controller.navigate(TrekHome) }
        }
    }

    @Composable
    private fun MapPage(isLarge: Boolean, onSos: (IntRect) -> Unit) = MapAndSheet(
        map = { Box(Modifier.fillMaxSize().testTag("map").clickable { touched += "map" }) },
        sheet = { Box(Modifier.fillMaxWidth().height(150.dp)) },
        actions = { Box(Modifier.fillMaxWidth().height(56.dp).testTag("actions")) },
        sosButton = { button ->
            val size = if (isLarge) button.size(124.dp, 64.dp) else button.size(TouchSize.sos, TouchSize.sosHeight)
            Box(
                size.testTag("sos").clickable { touched += "sos" }
                    .onGloballyPositioned { onSos(IntRect(it.positionInWindow().round(), it.size)) },
            )
        },
        start = { Box(Modifier.size(40.dp, 52.dp).testTag("name")) },
        sign = { Box(Modifier.size(52.dp).testTag("sign")) },
    )

    /** Like the real one, it also takes the place of the clock and gives back the colour that was there before. */
    @Composable
    private fun RedBar() {
        val window = checkNotNull(LocalActivity.current).window
        DisposableEffect(Unit) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            val before = bars.isAppearanceLightStatusBars
            bars.isAppearanceLightStatusBars = false
            onDispose { bars.isAppearanceLightStatusBars = before }
        }
        Column(Modifier.testTag("bar").fillMaxWidth().background(Color.Red).statusBarsPadding()) {
            Box(Modifier.height(56.dp))
        }
    }

    private fun place(name: String): DpRect = rule.onNodeWithTag(name).getUnclippedBoundsInRoot()

    private fun isClockDark(): Boolean {
        rule.waitForIdle()
        val window = rule.activity.window
        return WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars
    }

    private fun <T> frames(change: () -> Unit, read: () -> T): List<T> {
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread(change)
        return List(40) {
            rule.mainClock.advanceTimeByFrame()
            read()
        }.also {
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
        }
    }

    @Test
    fun `the map begins at the top edge, and below a red bar`() {
        show()
        assertEquals(0.dp, place("map").top)
        assertEquals(844.dp, place("map").bottom)
        assertEquals(40.dp, place("sos").top)
        // In every frame the page is where it belongs with or without the bar.
        fun seen(): Triple<Boolean, Dp, Dp> {
            val hasBar = rule.onAllNodes(hasTestTag("bar")).fetchSemanticsNodes().isNotEmpty()
            return Triple(hasBar, place("map").top, place("sos").top)
        }
        val without = Triple(false, 0.dp, 40.dp)
        val with = Triple(true, 80.dp, 96.dp)
        assertEquals(listOf(without, with), (listOf(seen()) + frames({ redBar = true }) { seen() }).distinct())
        assertEquals(listOf(with, without), (listOf(seen()) + frames({ redBar = false }) { seen() }).distinct())
    }

    @Test
    fun `sideways, the map goes on behind the tabs, and nothing else does`() {
        show(SIDEWAYS)
        assertEquals(0.dp, place("map").top)
        assertEquals(0.dp, place("map").left)
        // The sheet has its part of the whole window.
        val sheet = 844.dp - panelWidth(844.dp)
        assertEquals((sheet - 120.dp).value, place("sos").left.value, 0.5f)
        assertEquals(40.dp, place("sos").top)
        assertEquals(130.dp, place("name").left)
        assertEquals((sheet + 16.dp).value, place("actions").left.value, 0.5f)
        assertEquals(828.dp, place("actions").right)
        // Its own space for the clock is used up by the frame, as for every other page.
        assertEquals(24.dp, place("tabs").top)
        redBar = true
        rule.waitForIdle()
        assertEquals(96.dp, place("sos").top)
    }

    @Test
    fun `from right to left, the map also goes on behind the clock and the tabs`() {
        show(SIDEWAYS, isRtl = true)
        assertEquals(730.dp, place("tabs").left)
        assertEquals(0.dp, place("map").top)
        assertEquals(844.dp, place("map").right)
        assertEquals(40.dp, place("sos").top)
        assertEquals((panelWidth(844.dp) + 16.dp).value, place("sos").left.value, 0.5f)
        assertEquals(714.dp, place("name").right)
    }

    @Test
    fun `sideways the sheet is 338 wide, and SOS stands whole between it and the tabs`() {
        for (isRtl in listOf(false, true)) {
            show(SIDEWAYS, isRtl = isRtl)
            for (bar in listOf(false, true)) {
                redBar = bar
                rule.waitForIdle()
                val (tabs, button, actions) = listOf("tabs", "sos", "actions").map(::place)
                // The sheet is 16 wider than its button on both sides.
                assertEquals(338f, (actions.right - actions.left).value + 32f, 0.5f)
                if (isRtl) {
                    assertTrue("$button", button.right + 16.dp <= tabs.left && button.left - 32.dp >= actions.right)
                } else {
                    assertTrue("$button", button.left - 16.dp >= tabs.right && button.right + 32.dp <= actions.left)
                }
            }
            redBar = false
        }
    }

    /** The red bar makes the page wider than high. */
    @Test
    fun `in an almost square window, a red bar moves SOS only down`() {
        show("w880dp-h930dp-mdpi")
        val before = place("sos")
        redBar = true
        rule.waitForIdle()
        assertEquals(before.left, place("sos").left)
        assertEquals(before.top + 56.dp, place("sos").top)
    }

    /** By this a page decides about its layout, so the window seems as high as before. */
    @Test
    fun `a page knows how high the red bar is, in the same frame`() {
        var bar = 0.dp
        rule.setContent {
            TrekTalkTheme {
                AppFrame(messages, sosBars = { if (redBar) RedBar() }, tabs = {}) {
                    val height = LocalBarHeight.current
                    Box(Modifier.fillMaxSize().testTag("page").onGloballyPositioned { bar = height })
                }
            }
        }
        rule.runOnUiThread { rule.activity.showClock(CLOCK) }
        rule.waitForIdle()
        fun seen() = place("page").top to bar
        assertEquals(24.dp to 0.dp, seen())
        val coming = frames({ redBar = true }) { seen() }
        assertEquals(setOf(24.dp to 0.dp, 80.dp to 56.dp), (coming + (24.dp to 0.dp)).toSet())
        assertEquals(80.dp to 56.dp, coming.last())
        assertEquals(24.dp to 0.dp, frames({ redBar = false }) { seen() }.last())
    }

    @Test
    fun `on a tablet, the map goes on behind the tabs, and what is on the sheet does not`() {
        show(TABLET)
        assertEquals(0.dp, place("map").left)
        assertEquals(130.dp, place("actions").left)
        assertEquals(784.dp, place("actions").right)
        assertEquals(784.dp, place("sos").right)
        assertEquals(130.dp, place("name").left)
    }

    @Test
    fun `the tabs never cover SOS, however wide the window is`() {
        for (width in listOf(480, 520, 560, 590, 594, 600, 640, 700, 1100)) {
            for (font in listOf(1f, 2f)) {
                show("w${width}dp-h360dp-land-mdpi", font)
                val button = place("sos")
                val all = "$width, text $font: $button"
                assertTrue(all, button.left >= place("tabs").right + 16.dp && button.right <= width.dp - 16.dp)
                for (part in listOf("name", "sign", "actions")) {
                    assertTrue("$all, $part", place(part).left >= place("tabs").right)
                }
            }
        }
    }

    @Test
    fun `a finger on the tabs never reaches the map behind them`() {
        show(SIDEWAYS)
        rule.onNodeWithTag("tabs").performTouchInput { click() }
        assertEquals(listOf("tabs"), touched)
        rule.onNodeWithTag("map").performTouchInput { click(Offset(200f, 200f)) }
        assertEquals(listOf("tabs", "map"), touched)
    }

    /** As the page that explains why the location is needed does it. */
    @Test
    fun `what stands above the tabs does not keep their room beside it free once more`() {
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        rule.activityRule.scenario.recreate()
        rule.setContent {
            TrekTalkTheme {
                AppFrame(messages, sosBars = {}, tabs = { Box(Modifier.width(114.dp).fillMaxHeight()) }) {
                    Box(Modifier.behindClock(), propagateMinConstraints = true) {
                        Box(Modifier.aboveTabs()) { Box(Modifier.fillMaxSize().testTag("words")) }
                    }
                }
            }
        }
        assertEquals(0.dp, place("words").left)
        assertEquals(844.dp, place("words").right)
    }

    @Test
    fun `the part behind the clock can be touched`() {
        show()
        rule.onNodeWithTag("map").performTouchInput { click(Offset(100f, 5f)) }
        assertEquals(listOf("map"), touched)
    }

    @Test
    fun `while two pages are seen together, each keeps its place`() {
        isOnMap = false
        show()
        assertEquals(24.dp, place("history").top)
        fun seen() = listOf("history", "map", "sos").map { name ->
            rule.onAllNodes(hasTestTag(name)).fetchSemanticsNodes()
                .map { it.positionInRoot.y }.distinct()
        }
        val there = frames({
            isOnMap = true
            checkNotNull(nav).navigate(TrekHome)
        }) { seen() }
        assertTrue("never seen together", there.any { it[0].isNotEmpty() && it[1].isNotEmpty() })
        val back = frames({
            isOnMap = false
            checkNotNull(nav).popBackStack()
        }) { seen() }
        for ((index, top) in listOf(24f, 0f, 40f).withIndex()) {
            assertEquals(setOf(top), (there + back).flatMap { it[index] }.toSet())
        }
    }

    @Test
    fun `the clock can be read over the light map, also in dark mode`() {
        isDark = true
        show()
        assertTrue("over the map", isClockDark())
        redBar = true
        assertEquals("over a red bar", false, isClockDark())
        redBar = false
        assertTrue("without it again", isClockDark())
        isMapShown = false
        assertEquals("over the page that asks for the location", false, isClockDark())
        isMapShown = true
        assertTrue(isClockDark())
        // The bar comes over the map and goes over another page.
        redBar = true
        rule.waitForIdle()
        isOnMap = false
        rule.waitForIdle()
        redBar = false
        assertEquals("over a dark page", false, isClockDark())
        isDark = false
        assertTrue("over a light page", isClockDark())
        isOnMap = true
        assertTrue(isClockDark())
        isDark = true
        assertTrue("when it gets dark", isClockDark())
    }

    @Test
    fun `beside a dark sheet, the clock is white and the map behind it dark enough`() {
        isDark = true
        show(SIDEWAYS)
        assertEquals("the sheet is dark up to the top", false, isClockDark())
        val behind = ground.copy(alpha = CLOCK_SHADE).compositeOver(Color.White)
        val contrast = 1.05f / (behind.luminance() + 0.05f)
        assertTrue("$contrast", contrast >= 4.5f)
    }

    @Test
    fun `on a dark tablet, only the light map is behind the clock`() {
        isDark = true
        show(TABLET)
        assertTrue(isClockDark())
    }

    private fun checkMessage(look: String, font: Float, isRtl: Boolean, isBeside: Boolean) {
        show(look, font, isRtl, HOLD_LONGER)
        for (bar in listOf(false, true)) {
            redBar = bar
            rule.waitForIdle()
            val name = "$look, text $font, right to left $isRtl, red bar $bar"
            val text = rule.onNodeWithText(HOLD_LONGER).getUnclippedBoundsInRoot()
            val button = place("sos")
            val gap = 16.dp
            if (isBeside) {
                assertTrue(name, if (isRtl) text.left > button.right + gap else text.right < button.left - gap)
                assertTrue(name, text.top >= button.top)
            } else {
                assertTrue("$name: $text, $button", text.top > button.bottom + gap)
            }
            val width = rule.activity.resources.configuration.screenWidthDp.dp
            assertTrue("$name: $text", text.left >= 0.dp && text.right <= width)
        }
        rule.onNodeWithTag("sos").performTouchInput { click() }
        assertEquals(listOf("sos"), touched)
    }

    @Test
    fun `a message stands below SOS`() = checkMessage(UPRIGHT, 1f, isRtl = false, isBeside = false)

    @Test
    fun `a message stands below SOS from right to left`() = checkMessage(UPRIGHT, 1f, isRtl = true, isBeside = false)

    @Test
    fun `a message stands below the larger SOS of large text`() =
        checkMessage(UPRIGHT, 2f, isRtl = false, isBeside = false)

    @Test
    fun `a message stands below SOS on a small phone`() = checkMessage(SMALL, 1f, isRtl = false, isBeside = false)

    @Test
    fun `sideways, a message stands beside SOS`() = checkMessage(SIDEWAYS, 1f, isRtl = false, isBeside = true)

    @Test
    fun `sideways from right to left, a message stands beside SOS`() =
        checkMessage(SIDEWAYS, 1f, isRtl = true, isBeside = true)

    @Test
    fun `sideways with large text, a message stands beside SOS`() =
        checkMessage(SIDEWAYS, 2f, isRtl = false, isBeside = true)
}
