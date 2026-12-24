package com.trektalk.trek

import android.app.Application
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
    private var checks = 0
    private var usualMode by mutableStateOf(TrackingMode.Endurance)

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

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            TrekTalkTheme {
                TrekScreen(
                    state, isAllowed = true, isDenied = false, sosButton = { Text("SOS", it) },
                    checkButton = { TextButton({ checks++ }) { Text("Check") } },
                    onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { mode, _ -> started += mode },
                    onFinish = {}, onFinishInterrupted = {}, onCompany = {}, hasContact = true, onContact = {},
                    usualMode = usualMode,
                    background = Dispatchers.Unconfined,
                )
            }
        }
    }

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
    fun `one of the two modes is chosen`() {
        show()
        checkModes()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun `the modes stand below each other with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        checkModes()
        val first = rule.onNodeWithText("Endurance").getUnclippedBoundsInRoot()
        assertTrue(rule.onNodeWithText("Performance").getUnclippedBoundsInRoot().top >= first.bottom)
    }

    @Test
    fun `a running trek is read above the map and the deck only offers to finish it`() {
        state = recording()
        show()
        val key = rule.onNodeWithContentDescription("Show my location").getUnclippedBoundsInRoot()
        for (text in listOf("Recording", "Performance", "8.43 km", "642 m", "Distance", "Time")) {
            val figure = rule.onNodeWithText(text).getUnclippedBoundsInRoot()
            assertTrue("$text is not above the map", figure.bottom <= key.top)
        }
        val touched = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.first()
                ?: node.config[SemanticsProperties.Text].first().text
        }
        // Without a squad there is nothing to change.
        assertEquals(setOf("Trekking with: Only me", "Show my location", "Finish trek"), touched.toSet())
        rule.onNodeWithContentDescription("Trekking with: Only me").assertIsNotEnabled()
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

    private fun isClimbShown() =
        rule.onAllNodes(hasContentDescription("Climb so far")).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `the climb is shown while recording if there are heights`() {
        state = recording()
        show()
        assertTrue(isClimbShown())
        state = recording(hasHeights = false)
        rule.waitForIdle()
        assertTrue(!isClimbShown())
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `on a small phone the map keeps the height of the climb`() {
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
