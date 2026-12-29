package com.trektalk.trek

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.screens.TrekCheckScreen
import com.trektalk.trek.view.screens.TrekScreen
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Otherwise texts have no real width.
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class TrekScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val before = TrekState(whereabouts = Whereabouts(0))
    private var state by mutableStateOf(before)
    private val started = mutableListOf<TrackingMode>()
    private var finished = 0
    private var checks = 0
    private val asked = mutableListOf<String>()
    private var usualMode by mutableStateOf<TrackingMode?>(null)
    private val changed = mutableListOf<TrackingMode>()
    private var isAllowed by mutableStateOf(true)
    private val looked = mutableListOf<Long>()
    private var closed = 0

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
    }

    private fun recording(hasHeights: Boolean = true, mode: TrackingMode = TrackingMode.Performance) = before.copy(
        current = TrekView(
            Trek(1, System.currentTimeMillis() - 60_000, null, mode),
            List(200) {
                val height = if (hasHeights) 3_000.0 + it else null
                TrackPoint(it + 1L, 1, it * 3_000L, 32 + it * 0.0001, 77.0, 5f, height, null, null)
            },
            TrackStats(8_430.0, 642.0),
        ),
        isRecording = true,
    )

    private fun show(sosButton: @Composable (Modifier) -> Unit = { Text("SOS", it) }) = rule.setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            TrekTalkTheme {
                TrekScreen(
                    state, isAllowed, isDenied = !isAllowed, sosButton,
                    checkButton = { TextButton({ checks++ }) { Text("Check") } },
                    onAllow = { asked += "allow" }, onSettings = { asked += "settings" }, onFollowPhone = {},
                    onStart = { mode, _, _ -> started += mode },
                    onFinish = { finished++ }, onFinishInterrupted = { finished++ }, onCompany = { _, _ -> },
                    hasContact = true, onContact = {},
                    usualMode = usualMode,
                    background = Dispatchers.Unconfined,
                    onChangeMode = { changed += it },
                    onLook = { looked += it },
                    onCloseSaved = { closed++ },
                )
            }
        }
    }

    private fun bounds(text: String) = rule.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun isShown(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun myLocation() = rule.onNodeWithContentDescription("Show my location").getUnclippedBoundsInRoot()

    private fun checkModes() {
        val isRadioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        val endurance = rule.onNodeWithText("Endurance").assert(isRadioButton).assertIsSelected()
        val performance = rule.onNodeWithText("Performance").assert(isRadioButton).assertIsNotSelected()
        // Screen readers hear the whole explanation and not the short one.
        endurance.assert(hasContentDescription("Best for long treks", substring = true))
        performance.assert(hasContentDescription("more battery use", substring = true))
        performance.performClick()
        performance.assertIsSelected()
        endurance.assertIsNotSelected()
    }

    @Test
    fun `one of the two modes is chosen, and they stand side by side`() {
        show()
        checkModes()
        assertEquals(bounds("Endurance").top, bounds("Performance").top)
        assertTrue(bounds("Endurance").right <= bounds("Performance").left)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun `the modes stand below each other with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        // Only the first may be in sight.
        rule.onNodeWithText("Performance").performScrollTo()
        checkModes()
        assertTrue(bounds("Performance").top >= bounds("Endurance").bottom)
    }

    @Test
    fun `a running trek is read in the sheet, which only offers to finish it`() {
        state = recording()
        show()
        val finish = bounds("Finish trek")
        for (text in listOf("Recording", "Performance", "8.43 km", "642 m", "Distance", "Time", "Average pace", "Up")) {
            assertTrue("$text is not in the sheet", bounds(text).top >= myLocation().bottom)
            assertTrue("$text is not above the button", bounds(text).bottom <= finish.top)
        }
        val touched = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.first()
                ?: node.config[SemanticsProperties.Text].first().text
        }
        // Without a squad there is nothing to change.
        assertEquals(
            setOf(
                "Trekking with: Only me", "Show my location", "Show only the map", "Change tracking mode",
                "Finish trek",
            ),
            touched.toSet(),
        )
        rule.onNodeWithContentDescription("Trekking with: Only me").assertIsNotEnabled()
    }

    @Test
    fun `with a mode from Profile nothing is asked, and the trek starts with it`() {
        usualMode = TrackingMode.Performance
        show()
        assertTrue(!isShown("Endurance") && !isShown("Performance"))
        rule.onNodeWithText("Start trek").performClick()
        rule.waitForIdle()
        assertEquals(listOf(TrackingMode.Performance), started)
    }

    @Test
    fun `during a trek the other mode can be chosen, but not during an SOS`() {
        usualMode = TrackingMode.Endurance
        state = recording(mode = TrackingMode.Endurance)
        show()
        rule.onNodeWithText("Change tracking mode").performScrollTo().performClick()
        rule.onNode(hasText("Performance") and isSelectable()).performClick()
        rule.waitForIdle()
        assertEquals(listOf(TrackingMode.Performance), changed)
        assertTrue(isShown("Change tracking mode"))
        state = state.copy(isSosActive = true)
        rule.waitForIdle()
        rule.onNodeWithText("Change tracking mode").assertIsNotEnabled()
    }

    @Test
    fun `nothing of the old phase can be touched while it fades out`() {
        show()
        rule.mainClock.autoAdvance = false
        state = recording(mode = TrackingMode.Endurance)
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("Check").performClick()
        rule.onNodeWithText("Start trek").performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(0, checks)
        assertTrue(started.isEmpty())
    }

    private fun saved(hasHeights: Boolean = true) = before.copy(
        saved = recording(hasHeights).current?.run {
            copy(trek.copy(id = 7, endedAt = trek.startedAt + 15_000_000))
        },
    )

    @Test
    fun `after a trek its numbers are there, and a second tap does nothing`() {
        state = recording()
        show()
        rule.mainClock.autoAdvance = false
        state = saved()
        // The clock stands still, so the page must first hear of it.
        rule.waitForIdle()
        rule.mainClock.advanceTimeByFrame()
        val end = rule.mainClock.currentTime + 450
        while (rule.mainClock.currentTime < end) {
            rule.mainClock.advanceTimeBy(50)
            rule.onNodeWithText("Look at this trek").performClick()
            rule.onNodeWithText("Close").performSemanticsAction(SemanticsActions.OnClick)
        }
        assertTrue(looked.isEmpty() && closed == 0)
        rule.mainClock.advanceTimeBy(700)
        rule.mainClock.autoAdvance = true
        assertTrue(isShown("8.43 km · 4:10:00 · 642 m climb"))
        rule.onNodeWithText("Look at this trek").performClick()
        rule.onNodeWithText("Close").performClick()
        rule.waitForIdle()
        assertEquals(listOf(7L), looked)
        assertEquals(1, closed)
    }

    @Test
    fun `a trek without heights has no climb, and a held SOS stops the card`() {
        state = saved(hasHeights = false)
        show()
        assertTrue(isShown("8.43 km · 4:10:00 · – climb"))
        rule.runOnUiThread { SosTouch.began() }
        rule.onNodeWithText("Look at this trek").performClick()
        rule.onNodeWithText("Close").performClick()
        rule.waitForIdle()
        assertTrue(looked.isEmpty() && closed == 0)
    }

    @Test
    fun `a double tap on Finish trek does not start a new one, but SOS can be held at once`() {
        var taps = 0
        var touches = 0
        state = recording().copy(isRecording = false)
        show { modifier -> Text("SOS", modifier.clickable { touches++ }) }
        rule.onNodeWithText("Finish trek").performClick()
        assertEquals(1, finished)
        rule.mainClock.autoAdvance = false
        state = before
        rule.mainClock.advanceTimeByFrame()
        // A touch needs some time too.
        val end = rule.mainClock.currentTime + 450
        while (rule.mainClock.currentTime < end) {
            taps++
            rule.mainClock.advanceTimeBy(50)
            rule.onNodeWithText("Start trek").performClick()
            rule.onNodeWithText("Start trek").performSemanticsAction(SemanticsActions.OnClick)
            rule.onNodeWithText("Performance").performClick()
            rule.onNodeWithText("SOS").performClick()
        }
        assertTrue(taps > 0)
        assertEquals(taps, touches)
        assertTrue(started.isEmpty())
        rule.mainClock.advanceTimeBy(700)
        rule.mainClock.autoAdvance = true
        assertTrue(started.isEmpty())
        rule.onNodeWithText("Start trek").performClick()
        rule.waitForIdle()
        assertEquals(listOf(TrackingMode.Endurance), started)
    }

    @Test
    fun `while SOS is held nothing around it changes, and then all catches up`() {
        show()
        val sign = myLocation()
        rule.runOnUiThread { SosTouch.began() }
        for (next in listOf(recording(), recording().copy(isRecording = false), recording())) {
            state = next
            rule.waitForIdle()
            assertTrue(isShown("Start trek") && !isShown("Finish trek"))
            assertEquals(sign, myLocation())
        }
        // Another finger must not start a second trek.
        rule.onNodeWithText("Start trek").performClick()
        // Taking the button away would end the SOS.
        isAllowed = false
        rule.waitForIdle()
        assertTrue(started.isEmpty() && isShown("Start trek"))
        rule.runOnUiThread { SosTouch.ended() }
        rule.waitForIdle()
        assertTrue(isShown("Allow") && !isShown("Start trek"))
        isAllowed = true
        rule.waitForIdle()
        assertTrue(isShown("Finish trek") && !isShown("Start trek"))
    }

    @Test
    fun `while a finger holds SOS, a second one opens nothing`() {
        show()
        fun press(vararg texts: String) {
            for (text in texts) {
                rule.onNodeWithText(text).performClick()
                rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
            }
            rule.waitForIdle()
        }
        rule.runOnUiThread { SosTouch.began() }
        press("Start trek")
        rule.onNodeWithText("Check").performClick()
        assertEquals(0, checks)
        rule.runOnUiThread { SosTouch.ended() }
        state = recording()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.runOnUiThread { SosTouch.began() }
        press("Finish trek")
        assertTrue(!isShown("Finish this trek?"))
        rule.runOnUiThread { SosTouch.ended() }
        isAllowed = false
        rule.waitForIdle()
        rule.runOnUiThread { SosTouch.began() }
        press("Allow", "Open settings")
        assertEquals(emptyList<String>(), asked)
        assertTrue(started.isEmpty())
        rule.runOnUiThread { SosTouch.ended() }
        press("Allow")
        assertTrue(asked.isNotEmpty())
    }

    /** With a finger, the new page is touched. A screen reader can still be on a button of the old one. */
    @Test
    fun `what fades out cannot start or finish a trek a second time with a screen reader`() {
        fun pressAll(text: String) {
            val nodes = rule.onAllNodes(hasText(text) and hasClickAction())
            repeat(nodes.fetchSemanticsNodes().size) { nodes[it].performSemanticsAction(SemanticsActions.OnClick) }
        }

        fun change(from: TrekState, to: TrekState, vararg old: String) {
            state = from
            rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            state = to
            // The page learns of the new state only now, and draws it in the next frame.
            rule.waitForIdle()
            rule.mainClock.advanceTimeByFrame()
            rule.mainClock.advanceTimeByFrame()
            for (text in old) assertTrue("$text still fades", isShown(text))
            old.forEach(::pressAll)
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            assertTrue("started by ${old.toList()}", started.isEmpty())
            assertEquals("finished by ${old.toList()}", 0, finished)
        }
        show()
        val interrupted = recording().copy(isRecording = false)
        change(before, recording(), "Start trek")
        change(interrupted, before, "Continue", "Finish trek")
        change(interrupted, recording(), "Continue")
        change(recording(), before, "Finish trek")
        assertTrue(!isShown("Finish this trek?"))
    }

    @Test
    fun `the sheet glides to its new height with the own location, and never past it`() {
        show()
        val low = myLocation().top
        rule.mainClock.autoAdvance = false
        state = recording()
        val places = List(16) {
            rule.mainClock.advanceTimeBy(50)
            myLocation().top
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val high = myLocation().top
        assertTrue("$high is not above $low", high < low)
        assertEquals("only upwards", places.sortedDescending(), places)
        assertTrue("not in one step", places.any { it < low && it > high })
        assertEquals("in less than 0.8 seconds", high.value, places.last().value, 0.5f)
    }

    @Test
    fun `the line about the connection takes the place of the mode, and gives way to what is more important`() {
        val line = "No connection. Your trek is still being recorded."
        val lost = recording().copy(isSquadUnreachable = true)
        state = recording()
        show()
        assertTrue(!isShown(line) && isShown("Performance"))
        state = lost
        rule.waitForIdle()
        assertTrue(isShown(line) && isShown("Recording") && !isShown("Performance"))
        for ((next, message) in listOf(
            lost.copy(isGpsOn = false) to "Location is off. Turn it on to continue recording.",
            lost.copy(current = lost.current?.copy(points = emptyList())) to
                "Recording. Waiting for GPS; this is faster under open sky.",
            lost.copy(isRecording = false) to "Your trek was interrupted",
            before.copy(isSquadUnreachable = true) to "Start trek",
            recording() to "Performance",
        )) {
            state = next
            rule.waitForIdle()
            assertTrue("$message is missing", isShown(message))
            assertTrue("two messages: $message", !isShown(line))
        }
    }

    private fun isClimbShown() =
        rule.onAllNodes(hasContentDescription("Climb so far")).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `the climb has its place from the start, whether there are heights or not`() {
        state = recording(hasHeights = false)
        show()
        assertTrue(isClimbShown())
        val figure = bounds("Average pace")
        val finish = bounds("Finish trek")
        assertTrue("no room for the climb", finish.top - figure.bottom >= 76.dp)
        state = recording()
        rule.waitForIdle()
        assertTrue(isClimbShown())
        assertEquals(figure, bounds("Average pace"))
        assertEquals(finish, bounds("Finish trek"))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `on a small phone the climb is left out, so that the map keeps its room`() {
        state = recording()
        show()
        assertTrue(!isClimbShown())
    }

    @Test
    fun `open points come first and say how to fix them`() {
        rule.setContent {
            TrekTalkTheme {
                TrekCheckScreen(
                    listOf(
                        Check(R.string.check_location, true, R.string.check_location_advice, Intent()),
                        Check(R.string.check_notifications, false, R.string.check_notifications_advice, Intent("open")),
                    ),
                    onSettings = { if (it.action == "open") checks++ },
                )
            }
        }
        fun state(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)
        val open = rule.onNodeWithText("Notifications").assert(state("To fix")).getUnclippedBoundsInRoot()
        val ready = rule.onNodeWithText("Precise location").assert(state("Ready")).getUnclippedBoundsInRoot()
        assertTrue(open.bottom <= ready.top)
        rule.onNodeWithContentDescription("Open settings: Notifications").performClick()
        assertEquals(1, checks)
    }
}
