package com.trektalk.history

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.view.screens.HistoryScreen
import com.trektalk.history.view.screens.TrekDetailsScreen
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.TrekDetailsState
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class TrekScreensTest {
    @get:Rule
    val rule = createComposeRule()

    private val long = trek(5, "2026-09-27T06:10", 4, 38, 25)
    private val chart = hasContentDescription("Climb.", substring = true)

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        // As in a preview, a plain area stands in for the map.
        CompositionLocalProvider(LocalInspectionMode provides true) { TrekTalkTheme { content() } }
    }

    private fun showDetails(view: TrekView) = show {
        TrekDetailsScreen(TrekDetailsState(view), onExport = {}, Dispatchers.Unconfined)
    }

    @Test
    fun `a trek in the list says its day, its length and its mode, and opens`() {
        val opened = mutableListOf<Long>()
        show { HistoryScreen(HistoryState(listOf(long)), onOpen = { opened += it }) }
        rule.onNodeWithText("September 2026").assertIsDisplayed()
        val row = rule.onNode(hasText("Endurance", substring = true))
        val spoken = row.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertEquals("Sunday, September 27, 2026, Duration 4 hours, 38 minutes, 25 seconds", spoken)
        row.performClick()
        assertEquals(listOf(5L), opened)
    }

    @Test
    fun `before a place is chosen, the highest and the lowest one are shown`() {
        val view = walk(long)
        val heights = climb(view.points).map { it.altitude }
        showDetails(view)
        rule.onNode(hasText("Highest") and hasText(formatElevation(heights.max()))).assertIsDisplayed()
        rule.onNode(hasText("Lowest") and hasText(formatElevation(heights.min()))).assertIsDisplayed()
    }

    @Test
    fun `choosing a place on the climb shows its height and its distance in words`() {
        val view = walk(long)
        val place = climb(view.points)[100]
        showDetails(view)
        rule.onNode(chart).performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        val height = formatElevation(place.altitude)
        val distance = formatDistance(place.meters)
        rule.onNode(hasText("Height here") and hasText(height)).assertIsDisplayed()
        rule.onNode(hasText("From the start") and hasText(distance)).assertIsDisplayed()
        assertEquals(
            "$height high, $distance from the start",
            rule.onNode(chart).fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
    }

    @Test
    fun `a finger on the climb chooses a place without moving the climb`() {
        showDetails(walk(long))
        val before = rule.onNode(chart).fetchSemanticsNode().boundsInRoot
        rule.onNode(chart).performTouchInput { click(center) }
        rule.onNodeWithText("Height here").assertIsDisplayed()
        assertEquals(before, rule.onNode(chart).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun `without heights there is no climb, and the app does not claim that it was flat`() {
        showDetails(walk(long) { null })
        rule.onAllNodesWithText("Highest").assertCountEquals(0)
        rule.onNode(hasText("Elevation gain") and hasText("–")).assertIsDisplayed()
        rule.onNodeWithText("Export GPX").assertIsDisplayed()
    }
}
