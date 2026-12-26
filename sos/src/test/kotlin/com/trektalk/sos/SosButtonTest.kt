package com.trektalk.sos

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalSheetMessage
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.sos.view.components.HeldButton
import com.trektalk.sos.view.components.SosHold
import com.trektalk.sos.view.components.placeCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TITLE = "You are not on a trek"

/** How long the button is held, and what is said meanwhile. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class SosButtonTest {
    private var next by mutableStateOf(SosHold(SosAudience.AllSquads, squadCount = 5))
    private var place by mutableStateOf(Alignment.BottomEnd)
    private var isShown by mutableStateOf(true)
    private var activity: Activity? = null
    private var sent = 0
    private val messages = mutableListOf<String>()

    private var sheetMessage: ((String) -> Unit)? = null

    private fun check(animationSpeed: Float = 1f, test: ComposeUiTest.() -> Unit) {
        val speed = object : MotionDurationScale {
            override val scaleFactor = animationSpeed
        }
        runComposeUiTest(effectContext = speed) {
            mainClock.autoAdvance = false
            setContent {
                activity = LocalActivity.current
                TrekTalkTheme {
                    Box(Modifier.fillMaxSize(), place) {
                        CompositionLocalProvider(LocalSheetMessage provides sheetMessage) {
                            if (isShown) HeldButton(next, onSend = { sent++ }, onMessage = { messages += it })
                        }
                    }
                }
            }
            mainClock.advanceTimeByFrame()
            test()
        }
    }

    private val ComposeUiTest.button get() = onNodeWithContentDescription("SOS", substring = true)

    /** Waits until the button has it, as it would long before a finger comes. */
    private fun ComposeUiTest.change(hold: SosHold) {
        next = hold
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeBy(100)
    }

    private fun ComposeUiTest.press(millis: Long) {
        button.performTouchInput { down(center) }
        mainClock.advanceTimeBy(millis)
    }

    private fun ComposeUiTest.letGo() {
        button.performTouchInput { up() }
        mainClock.advanceTimeBy(100)
    }

    private fun ComposeUiTest.isThere(text: String) =
        onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun checkFiveSeconds(animationSpeed: Float) = check(animationSpeed) {
        press(4_900)
        letGo()
        assertEquals("just too short", 0, sent)
        assertEquals(listOf("No SOS was sent. Hold for 5 seconds to call all your squads."), messages)
        press(5_100)
        assertEquals("long enough", 1, sent)
        assertFalse("nothing is left to stop", isThere(TITLE))
        letGo()
        assertEquals(1, sent)
        assertEquals(1, messages.size)
    }

    @Test
    fun `an SOS to all squads needs 5 seconds`() = checkFiveSeconds(animationSpeed = 1f)

    @Test
    fun `it needs 5 seconds with animations off`() = checkFiveSeconds(animationSpeed = 0f)

    @Test
    fun `5 seconds are enough with slow animations`() = checkFiveSeconds(animationSpeed = 10f)

    @Test
    fun `every other SOS needs 3 seconds and shows no card`() = check {
        for (audience in SosAudience.entries - SosAudience.AllSquads) {
            change(SosHold(audience, squadCount = 1))
            sent = 0
            press(2_900)
            assertFalse("$audience", isThere(TITLE))
            letGo()
            assertEquals("$audience, just too short", 0, sent)
            press(3_100)
            letGo()
            assertEquals("$audience, long enough", 1, sent)
        }
    }

    @Test
    fun `the card comes after 1 second, counts down, and goes when the finger is lifted`() = check {
        press(900)
        assertFalse("a short touch shows nothing", isThere(TITLE))
        mainClock.advanceTimeBy(300)
        for (text in listOf(TITLE, "to all your squads. Let go to stop.", "4", "seconds left", "5 squads")) {
            assertTrue(text, isThere(text))
        }
        mainClock.advanceTimeBy(3_300)
        assertTrue(isThere("second left"))
        letGo()
        assertFalse(isThere(TITLE))
        assertEquals(0, sent)
    }

    @Test
    fun `with one squad, the card does not speak of several`() = check {
        change(next.copy(squadCount = 1))
        press(1_500)
        assertTrue(isThere("Keep holding to send an SOS to your squad. Let go to stop."))
        assertFalse(isThere("squads"))
        letGo()
    }

    @Test
    fun `who gets it cannot change under the finger`() = check {
        press(1_500)
        next = SosHold(SosAudience.TrekSquad, squadCount = 1)
        mainClock.advanceTimeBy(2_000)
        assertEquals("held for 3.5 seconds", 0, sent)
        assertTrue(isThere(TITLE))
        mainClock.advanceTimeBy(1_600)
        assertEquals(1, sent)
        letGo()
    }

    @Test
    fun `sheets know about the finger, until it is lifted`() = check {
        press(1_000)
        assertTrue(SosTouch.isHeld)
        letGo()
        assertFalse(SosTouch.isHeld)
        press(4_000)
        letGo()
        assertFalse(SosTouch.isHeld)
    }

    @Test
    fun `the screen does not turn while it is held, and turns again after it`() = check {
        fun orientation() = checkNotNull(activity).requestedOrientation
        press(1_000)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, orientation())
        letGo()
        assertEquals("let go too early", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientation())
        press(5_100)
        assertEquals("sent, but still held", ActivityInfo.SCREEN_ORIENTATION_LOCKED, orientation())
        letGo()
        assertEquals(1, sent)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientation())
        press(1_000)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, orientation())
        isShown = false
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeBy(100)
        assertEquals("the page is gone", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientation())
    }

    @Test
    fun `in a sheet, the message stands in the sheet`() {
        val inSheet = mutableListOf<String>()
        sheetMessage = { inSheet += it }
        check {
            press(1_000)
            letGo()
            assertEquals(1, inSheet.size)
            assertTrue(messages.isEmpty())
        }
    }

    @Test
    fun `a finger that slides off does not stop it`() = check {
        press(1_500)
        button.performTouchInput { moveBy(Offset(-600f, -900f)) }
        mainClock.advanceTimeBy(3_600)
        assertEquals(1, sent)
        letGo()
    }

    @Test
    fun `a screen reader hears who gets it before it is sent`() = check {
        for ((audience, text) in mapOf(
            SosAudience.AllSquads to "Everyone in all your squads gets a loud alarm",
            SosAudience.TrekSquad to "Everyone in your squad gets a loud alarm",
            SosAudience.EmergencyContact to "no squad gets this SOS",
            SosAudience.Nobody to "You are not in a squad, so no squad gets this SOS",
        )) {
            next = SosHold(audience, squadCount = 2)
            mainClock.advanceTimeByFrame()
            button.performSemanticsAction(SemanticsActions.OnClick)
            mainClock.advanceTimeBy(500)
            assertTrue("$audience", isThere(text))
            onNodeWithText("Cancel").performSemanticsAction(SemanticsActions.OnClick)
            mainClock.advanceTimeBy(500)
        }
        assertEquals(0, sent)
    }

    // The card in every window, with the button at the bottom as on Trek and at the top as on Squad

    @Test
    fun `the card fits on a phone`() = checkCardFits()

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the card fits on a phone on its side`() = checkCardFits()

    @Test
    @Config(qualifiers = "w360dp-h740dp-night-xhdpi", fontScale = 2f)
    fun `the card fits with very large text in the dark`() = checkCardFits()

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi", fontScale = 2f)
    fun `the card fits on a phone on its side with very large text`() = checkCardFits()

    private fun checkCardFits() = check {
        val isCard = SemanticsMatcher("the card") { node ->
            node.config.getOrNull(SemanticsProperties.PaneTitle)?.startsWith(TITLE) == true
        }
        for (corner in listOf(Alignment.BottomEnd, Alignment.TopEnd)) {
            place = corner
            mainClock.advanceTimeByFrame()
            press(1_500)
            val key = button.fetchSemanticsNode().boundsInRoot
            assertTrue("SOS is as high as a finger", key.height >= with(density) { 56.dp.toPx() })
            val window = checkNotNull(button.fetchSemanticsNode().root).semanticsOwner.rootSemanticsNode.size
            val card = onNode(isCard).fetchSemanticsNode().size
            assertTrue("it is drawn", card.height > 0)
            // Above or below the button, or beside it.
            val free = maxOf(key.top, window.height - key.bottom)
            val isBesideIt = card.width <= maxOf(key.left, window.width - key.right)
            val room = if (isBesideIt) window.height.toFloat() else free
            assertTrue("$card in $window, SOS at $key", card.height <= room)
            for (text in listOf("Keep holding", "seconds left", "5 squads")) assertTrue(text, isThere(text))
            letGo()
        }
    }

    @Test
    fun `the card never lies over the button`() {
        val density = Density(2f)
        val gap = with(density) { 12.dp.roundToPx() }
        // As high as a card with this text would be.
        val heightOf = { width: Int, scale: Float -> (100 + 300 * 680 * scale * scale / width).toInt() }
        for ((width, height) in listOf(720 to 1480, 822 to 1782, 1600 to 720, 1280 to 640, 1600 to 2560)) {
            val room = IntRect(32, 64, width - 32, height - 64)
            for (x in listOf(32, width / 2, width - 240)) {
                for (y in listOf(72, height / 2, height - 200)) {
                    val button = IntRect(x, y, x + 208, y + 112)
                    for (scale in listOf(1f, 1.3f, 2f)) {
                        val found = placeCard(room, button, gap, widest = 960, scale, heightOf)
                        val card = IntRect(
                            found.left, found.top, found.left + found.width,
                            found.top + heightOf(found.width, found.textScale),
                        )
                        val what = "$card, button $button, $width x $height, text $scale"
                        assertFalse(what, card.overlaps(button))
                        assertTrue(what, card.left >= room.left && card.right <= room.right)
                        assertTrue(what, card.top >= room.top && card.bottom <= room.bottom)
                    }
                }
            }
        }
    }
}
