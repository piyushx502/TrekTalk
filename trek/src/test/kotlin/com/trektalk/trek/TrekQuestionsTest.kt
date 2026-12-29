package com.trektalk.trek

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.location.LocationManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.components.LocationOffSheet
import com.trektalk.trek.view.components.SECOND_TAP_MILLIS
import com.trektalk.trek.view.screens.TrekScreen
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

private const val QUESTION = "Finish this trek?"
private const val FINISH = "Finish trek"
private const val LOCATION_OFF = "Location is off"

/** A trek ends only after a clear answer, and only once. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class TrekQuestionsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(recording(1))
    private var isAsked by mutableStateOf(true)
    private var isSosActive by mutableStateOf(false)
    private val done = mutableListOf<String>()
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            if (hapticFeedbackType == HapticFeedbackType.Confirm) done += "vibrate"
        }
    }

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
    }

    private fun recording(id: Long) = TrekState(
        current = TrekView(Trek(id, 0, null, TrackingMode.Endurance), emptyList(), TrackStats(0.0, 0.0)),
        isRecording = true, whereabouts = Whereabouts(0),
    )

    @Composable
    private fun Page() = CompositionLocalProvider(
        LocalInspectionMode provides true, LocalHapticFeedback provides haptics,
    ) {
        TrekTalkTheme {
            TrekScreen(
                state, isAllowed = true, isDenied = false, sosButton = { Text("SOS", it) }, checkButton = {},
                onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _, _ -> },
                onFinish = { done += "finish" }, onFinishInterrupted = { done += "finish interrupted" },
                onCompany = { _, _ -> }, hasContact = true, onContact = {}, background = Dispatchers.Unconfined,
            )
        }
    }

    private fun count(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().size
    private fun SemanticsNodeInteraction.press() = performSemanticsAction(SemanticsActions.OnClick)

    /** The key of the page has the same words, so the pill of the sheet is the last. */
    private fun finishKeys() = rule.onAllNodesWithText(FINISH)

    private fun back() {
        rule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        rule.waitForIdle()
    }

    private fun ask() {
        rule.waitForIdle()
        // A button that has just come does not take a touch at once.
        rule.mainClock.advanceTimeBy(SECOND_TAP_MILLIS)
        finishKeys()[0].performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(1, count(QUESTION))
        assertEquals("nothing ends before the answer", emptyList<String>(), done)
    }

    private fun open() {
        rule.setContent { Page() }
        ask()
    }

    private fun checkKept() {
        rule.waitForIdle()
        assertEquals(0, count(QUESTION))
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `the trek is finished once, with a vibration, after the sheet is gone`() {
        open()
        rule.mainClock.autoAdvance = false
        finishKeys()[1].press()
        rule.mainClock.advanceTimeBy(200)
        assertEquals("the sheet still sinks", emptyList<String>(), done)
        finishKeys()[1].press()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(0, count(QUESTION))
        assertEquals(listOf("vibrate", "finish"), done)
    }

    /** The highest window takes every touch, so the button of the page below a sheet cannot be reached. */
    @Test
    fun `only one SOS button can be touched, with a sheet and without, and a held one stays`() {
        fun buttons() = rule.onAllNodesWithText("SOS").fetchSemanticsNodes()
        rule.setContent { Page() }
        rule.waitForIdle()
        val page = buttons().single()
        ask()
        val both = buttons()
        assertEquals("one in the page and one in the sheet", 2, both.map { it.root }.distinct().size)
        assertEquals(2, both.size)
        assertEquals("they are at one place", setOf(page.boundsInWindow), both.map { it.boundsInWindow }.toSet())
        rule.runOnUiThread { SosTouch.began() }
        rule.waitForIdle()
        assertEquals("the one of the page is not taken from under a finger", 2, count("SOS"))
        assertTrue("it is still the same one", buttons().any { it.id == page.id })
        rule.runOnUiThread { SosTouch.ended() }
        rule.waitForIdle()
        rule.onNodeWithText("Keep recording").performClick()
        checkKept()
        assertEquals(page.id, buttons().single().id)
    }

    @Test
    fun `keep recording, a tap beside the sheet and the way back keep recording`() {
        open()
        rule.onNodeWithText("Keep recording").performClick()
        checkKept()
        ask()
        rule.onNodeWithContentDescription("Close sheet").press()
        checkKept()
        ask()
        back()
        checkKept()
    }

    @Test
    fun `the question goes with its trek`() {
        for (next in listOf(
            TrekState(whereabouts = Whereabouts(0)), recording(1).copy(isRecording = false), recording(2),
            recording(1).copy(isSosActive = true),
        )) {
            if (next.current == null) open() else ask()
            state = next
            checkKept()
            state = recording(1)
            checkKept()
        }
    }

    @Test
    fun `a trek that ends while the sheet sinks is not finished twice`() {
        open()
        rule.mainClock.autoAdvance = false
        finishKeys()[1].press()
        rule.mainClock.advanceTimeBy(200)
        state = TrekState(whereabouts = Whereabouts(0))
        rule.mainClock.autoAdvance = true
        checkKept()
    }

    @Test
    fun `while the SOS button is held the sheet stays, and the answer no longer counts for another trek`() {
        open()
        SosTouch.began()
        finishKeys()[1].press()
        state = recording(2)
        rule.waitForIdle()
        assertEquals(1, count(QUESTION))
        SosTouch.ended()
        checkKept()
    }

    @Test
    fun `an SOS takes the sheet away even if the finger is still there`() {
        open()
        SosTouch.began()
        state = state.copy(isSosActive = true)
        checkKept()
    }

    @Test
    fun `the question survives turning the phone`() {
        val phone = StateRestorationTester(rule)
        phone.setContent { Page() }
        ask()
        phone.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertEquals(1, count(QUESTION))
        rule.mainClock.advanceTimeBy(1_000)
        finishKeys()[1].press()
        rule.waitForIdle()
        assertEquals(listOf("vibrate", "finish"), done)
    }

    @Test
    fun `a second tap does not finish the trek, whatever the animation speed is`() {
        for (speed in listOf(0f, 1f)) {
            val scale = object : MotionDurationScale {
                override val scaleFactor = speed
            }
            done.clear()
            runComposeUiTest(effectContext = scale) {
                mainClock.autoAdvance = false
                setContent { Page() }
                advance(500)
                val keys = onAllNodes(hasText(FINISH))
                keys[0].press()
                advance(SECOND_TAP_MILLIS - 200)
                keys[1].press()
                advance(100)
                assertEquals("speed $speed", emptyList<String>(), done)
                assertTrue(has(QUESTION))
                advance(700)
                keys[1].press()
                advance(1_000)
                assertEquals("speed $speed", listOf("vibrate", "finish"), done)
                assertFalse(has(QUESTION))
            }
        }
    }

    /** In small steps, because the sheet is laid out only between them. */
    private fun ComposeUiTest.advance(millis: Long) = repeat((millis / 50).toInt()) {
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeBy(50)
        waitForIdle()
    }

    private fun ComposeUiTest.has(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `the SOS button stays at the top, and the harmless answer is last`() {
        open()
        val button = rule.onAllNodesWithText("SOS").onLast().getBoundsInRoot()
        assertEquals(16.dp, button.top)
        assertTrue(rule.onNodeWithText(QUESTION).getBoundsInRoot().top >= button.top + TouchSize.sosHeight)
        val finish = finishKeys()[1].getBoundsInRoot()
        val keep = rule.onNodeWithText("Keep recording").getBoundsInRoot()
        assertEquals("beside each other", finish.top, keep.top)
        assertTrue(finish.right < keep.left)
        assertEquals((finish.right - finish.left).value, (keep.right - keep.left).value, 1f)
    }

    @Test
    fun `from right to left the harmless answer is on the left`() {
        // As in the app's manifest. Without it, windows of their own are never turned.
        RuntimeEnvironment.getApplication().applicationInfo.flags += ApplicationInfo.FLAG_SUPPORTS_RTL
        rule.setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Page() } }
        ask()
        val keep = rule.onNodeWithText("Keep recording").getBoundsInRoot()
        assertTrue(keep.right < finishKeys()[1].getBoundsInRoot().left)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun `with large text the answers stand below each other`() {
        RuntimeEnvironment.setFontScale(2f)
        open()
        val finish = finishKeys()[1].getBoundsInRoot()
        val keep = rule.onNodeWithText("Keep recording").getBoundsInRoot()
        assertTrue(keep.top > finish.bottom)
        assertEquals(finish.left to finish.right, keep.left to keep.right)
    }

    // Location is off

    private val location = shadowOf(
        RuntimeEnvironment.getApplication().getSystemService(Context.LOCATION_SERVICE) as LocationManager,
    )

    private fun openLocation() {
        location.setLocationEnabled(false)
        rule.setContent {
            TrekTalkTheme {
                LocationOffSheet(isAsked, isSosActive, { Text("SOS", it) }, onClose = { isAsked = false })
            }
        }
        rule.waitForIdle()
        assertEquals(1, count(LOCATION_OFF))
    }

    private fun startedPage() = shadowOf(rule.activity).nextStartedActivity?.action

    @Test
    fun `open settings leads to the location settings once, and the sheet is gone`() {
        openLocation()
        rule.onNodeWithText("Open settings").press()
        rule.waitForIdle()
        assertEquals(0, count(LOCATION_OFF))
        assertEquals(Settings.ACTION_LOCATION_SOURCE_SETTINGS, startedPage())
        assertNull(startedPage())
    }

    @Test
    fun `cancel and the way back open nothing`() {
        openLocation()
        rule.onNodeWithText("Cancel").performClick()
        rule.waitForIdle()
        assertEquals(0, count(LOCATION_OFF))
        isAsked = true
        rule.waitForIdle()
        assertEquals(1, count(LOCATION_OFF))
        back()
        assertEquals(0, count(LOCATION_OFF))
        assertNull(startedPage())
    }

    @Test
    fun `it goes away when the user comes back with location on, and only then`() {
        openLocation()
        fun leaveAndReturn() {
            rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            rule.waitForIdle()
        }
        leaveAndReturn()
        assertEquals(1, count(LOCATION_OFF))
        location.setLocationEnabled(true)
        leaveAndReturn()
        assertEquals(0, count(LOCATION_OFF))
    }

    @Test
    fun `it does not cover the page of an SOS`() {
        openLocation()
        isSosActive = true
        rule.waitForIdle()
        assertEquals(0, count(LOCATION_OFF))
        assertFalse(isAsked)
    }
}
