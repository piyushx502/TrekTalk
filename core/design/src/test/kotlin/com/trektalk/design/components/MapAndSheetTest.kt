package com.trektalk.design.components

import android.animation.ValueAnimator
import android.app.Application
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.R
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Whatever happens around it, the SOS button is whole, at its place and on top. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w1300dp-h1300dp-mdpi")
class MapAndSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private var window by mutableStateOf(DpSize(390.dp, 844.dp))
    private var font by mutableStateOf(1f)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private var tabs by mutableStateOf(117.dp)
    private var body by mutableStateOf(150.dp)
    private var hasStart by mutableStateOf(true)
    private var isBarConsumed by mutableStateOf(false)
    private var canSlide by mutableStateOf(false)
    private var isSmall by mutableStateOf(false)
    private var redBar by mutableStateOf(0.dp)
    private val covered = mutableListOf<Dp>()
    private val measured = mutableMapOf<String, Int>()
    private val made = mutableMapOf<String, Int>()
    private val touched = mutableListOf<String>()
    private var view: View? = null

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
        setAnimations(1f)
    }

    private fun setAnimations(scale: Float) = ReflectionHelpers.callStaticMethod<Unit>(
        ValueAnimator::class.java, "setDurationScale", ClassParameter.from(Float::class.javaPrimitiveType, scale),
    )

    private fun show() {
        rule.setContent {
            view = LocalView.current
            CompositionLocalProvider(
                LocalDensity provides Density(1f, font), LocalLayoutDirection provides direction,
                LocalTabRoom provides WindowInsets(bottom = tabs), LocalBarHeight provides redBar,
            ) {
                TrekTalkTheme {
                    val bar = WindowInsets.systemBars.only(WindowInsetsSides.Top)
                    // The frame of the app, once with and once without a red bar at the top.
                    val frame = if (isBarConsumed) {
                        Modifier.padding(top = 90.dp).consumeWindowInsets(bar)
                    } else {
                        Modifier
                    }
                    Box(Modifier.fillMaxSize(), Alignment.TopStart) {
                        Box(Modifier.requiredSize(window).align(Alignment.Center).testTag("window").then(frame)) {
                            Parts()
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Composable
    private fun Parts() = MapAndSheet(
        map = {
            SideEffect { if (covered.lastOrNull() != it.bottom) covered += it.bottom }
            Watched("map", Modifier.fillMaxSize())
        },
        sheet = { Watched("sheet", Modifier.fillMaxWidth().height(body)) },
        actions = { Watched("actions", Modifier.fillMaxWidth().height(if (font > 1f) 72.dp else 56.dp)) },
        sosButton = { Watched("sos", it.size(if (font > 1f) 124.dp else 104.dp, if (font > 1f) 64.dp else 56.dp)) },
        // It takes everything that it is given.
        start = { if (hasStart) Watched("start", Modifier.fillMaxSize()) },
        sign = { Watched("sign", Modifier.size(52.dp)) },
        slide = if (canSlide) {
            SheetSlide(isSmall, { isSmall = it }) { Watched("strip", Modifier.fillMaxWidth().height(28.dp)) }
        } else {
            null
        },
    )

    @Composable
    private fun Watched(name: String, modifier: Modifier) {
        DisposableEffect(Unit) {
            made[name] = (made[name] ?: 0) + 1
            onDispose { }
        }
        Box(
            modifier.testTag(name).clickable { touched += name }.layout { part, limits ->
                measured[name] = (measured[name] ?: 0) + 1
                part.measure(limits).run { layout(width, height) { place(0, 0) } }
            },
        )
    }

    /** Where it is in the window that is tested. */
    private fun place(name: String): DpRect {
        val base = rule.onNodeWithTag("window").getUnclippedBoundsInRoot()
        val it = rule.onNodeWithTag(name).getUnclippedBoundsInRoot()
        return DpRect(it.left - base.left, it.top - base.top, it.right - base.left, it.bottom - base.top)
    }

    private fun places() = listOf("map", "sheet", "actions", "sos", "start", "sign").associateWith(::place)

    private fun DpRect.isApart(from: DpRect) =
        left >= from.right || right <= from.left || top >= from.bottom || bottom <= from.top

    /** Changes something and gives what [read] sees in every frame of the next second. */
    private fun <T> frames(change: () -> Unit, read: () -> T): List<T> {
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread(change)
        return List(64) {
            rule.mainClock.advanceTimeByFrame()
            read()
        }.also {
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
        }
    }

    @Test
    fun `the SOS button is whole and free at every size of the window and of the text`() {
        show()
        val sizes = listOf(
            390 to 844, 360 to 740, 360 to 640, 320 to 480, 320 to 400, 412 to 915, 590 to 500, 686 to 336,
            686 to 280, 560 to 200, 800 to 1256, 1100 to 776,
        )
        val cases = sizes.flatMap { size -> listOf(1f, 2f).map { size to it } }
            .flatMap { (size, scale) -> listOf(0, 150, 2_000).map { Triple(size, scale, it) } }
        for ((size, scale, content) in cases) {
            val (width, height) = size
            window = DpSize(width.dp, height.dp)
            font = scale
            tabs = if (needsRail(width.dp, height.dp)) 0.dp else 117.dp
            body = content.dp
            rule.waitForIdle()
            val name = "$width x $height, text $scale, content $content"
            val all = places()
            val sos = all.getValue("sos")
            assertEquals(name, if (scale > 1f) 64.dp else 56.dp, sos.height)
            assertEquals(name, 16.dp, sos.top)
            assertTrue(name, sos.left >= 0.dp && sos.right <= width.dp && sos.bottom <= height.dp)
            for (part in listOf("sheet", "actions", "start", "sign")) {
                // What scrolls is higher than what can be seen of it.
                if (part == "sheet" && content > 150) continue
                val other = all.getValue(part)
                assertTrue("$name: $part $other lies over $sos", other.isApart(sos))
            }
            val actions = all.getValue("actions")
            assertTrue("$name: $actions", actions.bottom <= height.dp - tabs && actions.top >= 0.dp)
            assertEquals(name, if (scale > 1f) 72.dp else 56.dp, actions.height)
            assertTrue(name, all.getValue("sign").isApart(actions))
            assertTrue(name, all.getValue("start").isApart(all.getValue("sign")))
        }
    }

    @Test
    fun `an upright phone looks as it is drawn`() {
        show()
        val all = places()
        assertEquals(DpRect(0.dp, 0.dp, 390.dp, 844.dp), all["map"])
        assertEquals(DpRect(270.dp, 16.dp, 374.dp, 72.dp), all["sos"])
        assertEquals(DpRect(16.dp, 662.dp, 374.dp, 718.dp), all["actions"])
        // 117 for the tabs, 9 above them, 56 for the action, 12 between, 150 for the content and 16 above it.
        assertEquals(DpRect(322.dp, 420.dp, 374.dp, 472.dp), all["sign"])
        assertEquals(258.dp, all.getValue("start").right)
        assertEquals(408.dp, all.getValue("start").bottom)
        assertEquals(listOf(360.dp), covered)
    }

    @Test
    fun `beside the map, the sheet has the whole height`() {
        window = DpSize(686.dp, 336.dp)
        tabs = 0.dp
        show()
        val all = places()
        // The sheet is 280 wide.
        assertEquals(DpRect(286.dp, 16.dp, 390.dp, 72.dp), all["sos"])
        assertEquals(DpRect(338.dp, 268.dp, 390.dp, 320.dp), all["sign"])
        assertEquals(DpRect(422.dp, 264.dp, 670.dp, 320.dp), all["actions"])
        assertEquals(16.dp, all.getValue("sheet").top)
        assertEquals(DpRect(0.dp, 0.dp, 438.dp, 336.dp), all["map"])
        assertEquals(listOf(0.dp), covered)
    }

    @Test
    fun `from right to left, everything is mirrored`() {
        direction = LayoutDirection.Rtl
        show()
        assertEquals(DpRect(16.dp, 16.dp, 120.dp, 72.dp), place("sos"))
        assertEquals(16.dp, place("sign").left)
        assertEquals(132.dp, place("start").left)
        window = DpSize(686.dp, 336.dp)
        rule.waitForIdle()
        assertEquals(296.dp, place("sos").left)
        assertEquals(16.dp, place("actions").left)
    }

    @Test
    fun `the sheet glides evenly to its new height, and only its place changes`() {
        show()
        for (height in listOf(250.dp, 60.dp)) {
            val from = place("sign").top
            val to = from + body - height
            covered.clear()
            measured.clear()
            val seen = frames({ body = height }) { Triple(place("sign").top, place("sos"), place("actions")) }
            val tops = seen.map { it.first }
            val steps = tops.zipWithNext { a, b -> if (to < from) a - b else b - a }
            assertTrue("$tops", steps.all { it >= 0.dp })
            assertEquals(to, tops.last())
            assertTrue("$tops", tops.count { it != from && it != to } in 24..30)
            assertEquals("The SOS button moved", 1, seen.map { it.second }.distinct().size)
            assertEquals("The actions moved", 1, seen.map { it.third }.distinct().size)
            assertEquals(1, covered.size)
            assertEquals("The map was measured", null, measured["map"])
            assertEquals(1, measured["sheet"])
        }
    }

    @Test
    fun `a red bar moves the SOS button only down, also in an almost square window`() {
        tabs = 0.dp
        show()
        // The test makes the page lower itself, so in the page the button stays where it is.
        for ((width, height) in listOf(766 to 860, 860 to 870, 860 to 850, 390 to 844)) {
            window = DpSize(width.dp, height.dp)
            redBar = 0.dp
            rule.waitForIdle()
            val without = place("sos")
            window = DpSize(width.dp, (height - 110).dp)
            redBar = 110.dp
            rule.waitForIdle()
            assertEquals("$width x $height", without, place("sos"))
        }
    }

    @Test
    fun `without animations the new height is there at once`() {
        setAnimations(0f)
        show()
        val from = place("sign").top
        val tops = frames({ body = 250.dp }) { place("sign").top }
        assertEquals(setOf(from - 100.dp), tops.drop(1).toSet())
    }

    private fun handle() =
        rule.onNode(hasContentDescription("Show only the map") or hasContentDescription("Show the whole panel"))

    /** Moves a finger over the window, because the sheet moves below it. */
    private fun slide(by: Dp, lift: Boolean = true) {
        val at = handle().getUnclippedBoundsInRoot()
        rule.onRoot().performTouchInput {
            down(Offset(((at.left + at.right) / 2).toPx(), at.top.toPx() + 14))
            repeat(20) {
                advanceEventTime(50)
                moveBy(Offset(0f, by.toPx() / 20))
            }
            advanceEventTime(500)
            if (lift) up()
        }
        rule.waitForIdle()
    }

    @Test
    fun `the sheet is pushed down to the strip and pulled up again, and SOS stays where it is`() {
        canSlide = true
        show()
        val before = places()
        slide(200.dp)
        assertTrue(isSmall)
        // The room of the tabs, the edge and the strip.
        rule.onNodeWithTag("strip").assertExists()
        rule.onNodeWithTag("actions").assertDoesNotExist()
        assertTrue("${place("sign")}", place("sign").top > before.getValue("sign").top + 100.dp)
        assertEquals(before["sos"], place("sos"))
        slide((-200).dp)
        assertFalse(isSmall)
        assertEquals(before, places())
    }

    @Test
    fun `the sheet follows the finger, and a short way brings it back`() {
        canSlide = true
        show()
        val before = places()
        slide(30.dp, lift = false)
        assertEquals(before.getValue("sign").top.value + 30, place("sign").top.value, 20f)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertFalse(isSmall)
        assertEquals(before, places())
    }

    @Test
    fun `one short and quick swipe is enough in both directions`() {
        canSlide = true
        show()
        for (by in listOf(45.dp, (-45).dp)) {
            val at = handle().getUnclippedBoundsInRoot()
            rule.onRoot().performTouchInput {
                down(Offset(((at.left + at.right) / 2).toPx(), at.top.toPx() + 30))
                repeat(2) {
                    advanceEventTime(16)
                    moveBy(Offset(0f, by.toPx() / 2))
                }
                up()
            }
            rule.waitForIdle()
            assertEquals(by > 0.dp, isSmall)
        }
        // A slow finger does not have to go to the middle either.
        slide(60.dp)
        assertTrue(isSmall)
        slide((-60).dp)
        assertFalse(isSmall)
    }

    @Test
    fun `a tap changes the size, but not while SOS is held, and beside the map there is no handle`() {
        canSlide = true
        show()
        SosTouch.began()
        handle().performClick()
        slide(200.dp)
        assertFalse(isSmall)
        SosTouch.ended()
        handle().performClick()
        rule.waitForIdle()
        assertTrue(isSmall)
        val sos = place("sos")
        SosTouch.began()
        slide((-200).dp)
        assertTrue(isSmall)
        assertEquals(sos, place("sos"))
        SosTouch.ended()
        window = DpSize(686.dp, 336.dp)
        rule.waitForIdle()
        rule.onNodeWithTag("actions").assertExists()
        rule.onNodeWithTag("strip").assertDoesNotExist()
    }

    @Test
    fun `turning the phone moves nothing step by step and makes nothing anew`() {
        show()
        val seen = frames({ window = DpSize(686.dp, 336.dp) }) { places() }
        assertEquals(1, seen.drop(1).distinct().size)
        val back = frames({ window = DpSize(390.dp, 844.dp) }) { places() }
        assertEquals(1, back.drop(1).distinct().size)
        assertEquals(listOf(1), made.values.distinct())
        assertEquals(6, made.size)
    }

    @Test
    fun `nothing moves while the SOS button is held`() {
        show()
        val before = places()
        SosTouch.began()
        val seen = frames({
            body = 250.dp
            tabs = 60.dp
        }) { places() - "sheet" }
        assertEquals(listOf(before - "sheet"), seen.distinct())
        assertEquals(1, covered.size)
        SosTouch.ended()
        rule.waitForIdle()
        assertEquals(before.getValue("sign").top - 100.dp + 57.dp, place("sign").top)
        assertEquals(before["sos"], place("sos"))
    }

    @Test
    fun `a finger on the SOS button stops a sheet that glides, until it is lifted`() {
        show()
        val from = place("sign").top
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { body = 250.dp }
        repeat(16) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
        }
        val half = place("sign").top
        assertTrue("$half", half < from && half > from - 100.dp)
        val held = frames({ SosTouch.began() }) { place("sign").top }
        assertEquals(listOf(half), held.distinct())
        SosTouch.ended()
        rule.waitForIdle()
        assertEquals(from - 100.dp, place("sign").top)
    }

    @Test
    fun `touches reach the SOS button and never the map through the sheet`() {
        show()
        rule.onNodeWithTag("sos").performTouchInput { click() }
        assertEquals(listOf("sos"), touched)
        // Between the content and the actions, and beside them.
        rule.onNodeWithTag("actions").performTouchInput { click(center.copy(y = -6f)) }
        rule.onNodeWithTag("actions").performTouchInput { click(center.copy(x = -8f)) }
        assertEquals(listOf("sos"), touched)
        hasStart = false
        rule.onNodeWithTag("sos").performTouchInput { click(center.copy(x = -100f)) }
        assertEquals(listOf("sos", "map"), touched)
    }

    @Test
    fun `the bar of the phone moves the SOS button but not the map, unless the app has used it already`() {
        show()
        val bars = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 24, 0, 0)).build()
        rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(checkNotNull(view), bars) }
        rule.waitForIdle()
        assertEquals(0.dp, place("map").top)
        assertEquals(40.dp, place("sos").top)
        assertEquals(40.dp, place("start").top)
        // A red bar, 90 high with that of the phone.
        val seen = frames({ isBarConsumed = true }) { place("sos").top }
        assertEquals(listOf(106.dp), seen.drop(1).distinct())
        assertEquals(90.dp, place("map").top)
        frames({ isBarConsumed = false }) { }
        assertEquals(40.dp, place("sos").top)
    }
}

class MapAndSheetPictures : Pictures() {
    @Test
    fun light() = picture("map-and-sheet", Look.Light) { InApp(Look.Light) { Drawn(1f) } }

    @Test
    fun dark() = picture("map-and-sheet", Look.Dark) { InApp(Look.Dark) { Drawn(1f) } }

    @Test
    fun largeText() = picture("map-and-sheet", Look.LargeText) { InApp(Look.LargeText) { Drawn(2f) } }

    @Test
    fun sideways() = picture("map-and-sheet", Look.Sideways) { InApp(Look.Sideways) { Drawn(1f) } }
}

@Composable
private fun Drawn(scale: Float) {
    val page = LocalPageColors.current
    val card = Modifier.fillMaxWidth().background(page.card, RoundedCornerShape(28.dp)).padding(Space.l)
    MapAndSheet(
        map = { Box(Modifier.background(page.tile)) },
        sheet = {
            SheetColumn {
                Text("Trek check: 2 to fix", card)
                Text("Endurance\nAbout every 12 s\nFor long treks", card)
                if (scale > 1f) Text("Performance\nEvery 3 s\nMore battery use", card)
            }
        },
        actions = { PillButton("Start trek", {}, Modifier.fillMaxWidth()) },
        sosButton = { Box(it.size(104.dp, 56.dp).background(SosRed, CircleShape)) },
        start = {
            Text("Sahyadri group", Modifier.background(page.card, RoundedCornerShape(20.dp)).padding(Space.l))
        },
        sign = { PillSign(R.drawable.ic_my_location, "Show my location", {}) },
    )
}
