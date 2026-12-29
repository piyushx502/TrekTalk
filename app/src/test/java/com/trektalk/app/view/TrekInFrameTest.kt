package com.trektalk.app.view

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toRect
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.behindClock
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.screens.TrekScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real Trek screen in the real frame. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Otherwise texts have no real width.
@Config(sdk = [34], application = Application::class)
class TrekInFrameTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val before = TrekState(whereabouts = Whereabouts(0))
    private val recording = before.copy(
        current = TrekView(
            Trek(1, System.currentTimeMillis() - 60_000, null, TrackingMode.Endurance), emptyList(),
            TrackStats(8_430.0, 642.0),
        ),
        isRecording = true,
    )
    private var state by mutableStateOf(before)
    private var isAllowed by mutableStateOf(true)
    private var hasRedBar by mutableStateOf(false)
    private var known: IntRect? = null

    @Composable
    private fun App() = AppFrame(
        remember { SnackbarHostState() },
        sosBars = { if (hasRedBar) Box(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp)) },
        tabs = { areBeside ->
            val bar = Modifier.statusBarsPadding()
            Box(if (areBeside) bar.width(114.dp).fillMaxHeight() else bar.fillMaxWidth().height(117.dp))
        },
        isMapOnTop = isAllowed,
    ) {
        Box(Modifier.behindClock(), propagateMinConstraints = true) {
            TrekScreen(
                state, isAllowed, isDenied = false,
                sosButton = { button ->
                    Box(
                        button.testTag("SOS").size(TouchSize.sos, TouchSize.sosHeight)
                            .onGloballyPositioned { known = IntRect(it.positionInWindow().round(), it.size) },
                    )
                },
                checkButton = {}, onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _, _ -> },
                onFinish = {}, onFinishInterrupted = {}, onCompany = { _, _ -> }, hasContact = true, onContact = {},
            )
        }
    }

    private fun check(name: String, place: Rect) {
        rule.waitForIdle()
        val buttons = rule.onAllNodesWithTag("SOS").fetchSemanticsNodes().map { it.boundsInWindow }
        assertEquals(name, setOf(place), buttons.toSet())
        assertEquals("$name: what the messages of the app know", place, known?.toRect())
    }

    private fun checkAll(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        rule.activityRule.scenario.recreate()
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { TrekTalkTheme { App() } }
        }
        rule.runOnUiThread { rule.activity.showClock(24) }
        rule.waitForIdle()
        for ((bar, top) in listOf(false to 40f, true to 96f)) {
            hasRedBar = bar
            isAllowed = true
            state = before
            rule.waitForIdle()
            val place = rule.onNodeWithTag("SOS").fetchSemanticsNode().boundsInWindow
            assertEquals("red bar $bar", top, place.top)
            isAllowed = false
            check("permission, red bar $bar", place)
            isAllowed = true
            check("map, red bar $bar", place)
            state = recording
            check("recording, red bar $bar", place)
            rule.mainClock.advanceTimeBy(1_000)
            rule.onNodeWithText("Finish trek").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Finish this trek?").assertExists()
            check("sheet, red bar $bar", place)
            rule.onNodeWithText("Keep recording").performClick()
            check("after the sheet, red bar $bar", place)
        }
    }

    @Test
    fun `SOS is at one place on the map, without the location and over a sheet`() = checkAll("w390dp-h844dp-mdpi")

    @Test
    fun `sideways, SOS is at one place too`() = checkAll("w844dp-h390dp-land-mdpi")

    @Test
    fun `on a small phone, SOS is at one place too`() = checkAll("w360dp-h640dp-mdpi")

    @Test
    fun `on a tablet, SOS is at one place too`() = checkAll("w1000dp-h800dp-land-mdpi")
}
