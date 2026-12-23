package com.trektalk.history

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.view.components.OpenCard
import com.trektalk.history.view.screens.HistoryScreen
import com.trektalk.history.view.screens.TrekDetailsScreen
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
import com.trektalk.shared.domain.trek.summary
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.TrekDetailsState
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun `a card says everything about its trek in words, and opens`() {
        val opened = mutableListOf<Long>()
        val trek = long.finished()
        val summary = checkNotNull(trek.summary)
        show { HistoryScreen(HistoryState(listOf(trek)), onOpen = { opened += it }) }
        rule.onNodeWithText("September 2026").assertIsDisplayed()
        rule.onNodeWithText("1 trek, ${formatDistance(summary.distanceMeters)}").assertIsDisplayed()
        val spoken = "Sunday, September 27, 2026, ${formatDistance(summary.distanceMeters)}, " +
            "Duration 4 hours, 38 minutes, 25 seconds, ${formatElevation(checkNotNull(summary.elevationGainMeters))} up"
        rule.onNodeWithContentDescription(spoken).performClick()
        rule.waitForIdle()
        assertEquals(listOf(5L), opened)
    }

    @Test
    fun `a card without heights does not claim that it was flat`() {
        show { HistoryScreen(HistoryState(listOf(FinishedTrek(long, walk(long) { null }.summary()))), onOpen = { }) }
        rule.onAllNodes(hasContentDescription(" up", substring = true)).assertCountEquals(0)
    }

    private fun card(day: Int) = rule.onNode(hasContentDescription("September $day, 2026", substring = true))

    /** Newest first: 27, 26, 25 and so on. */
    private val september = List(20) { trek(it + 1L, "2026-09-%02dT06:10".format(27 - it), 1).finished(points = 20) }

    @Test
    fun `a folded card first unfolds and then opens from its place`() {
        val card = OpenCard()
        val opened = mutableListOf<Long>()
        show { HistoryScreen(HistoryState(september), onOpen = { opened += it }, card = card) }
        rule.onNode(hasScrollAction()).performTouchInput { swipe(center, center - Offset(0f, 90f), 400) }
        rule.waitForIdle()
        val before = card(27).fetchSemanticsNode().boundsInRoot
        val month = rule.onNodeWithText("September 2026").fetchSemanticsNode().boundsInRoot
        assertTrue("$before is folded below $month", before.top < month.bottom)
        card(27).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(listOf(1L), opened)
        val place = checkNotNull(card.placeOf(1))
        val whole = card(26).fetchSemanticsNode().boundsInRoot
        assertEquals("the whole card", whole.height, place.height, 1f)
        assertTrue("$place below $month", place.top >= month.bottom)
    }

    @Test
    fun `before the first trek a button leads to the Trek tab`() {
        var started = 0
        show { HistoryScreen(HistoryState(emptyList()), onOpen = {}, onStart = { started++ }) }
        rule.onNodeWithText("Go to the Trek tab").performClick()
        assertEquals(1, started)
    }

    @Test
    fun `choosing a place on the climb shows its height and its distance in words`() {
        val view = walk(long)
        val place = climb(view.points)[100]
        showDetails(view)
        rule.onNodeWithText("Slide along the climb to look at a place.").assertIsDisplayed()
        rule.onNode(chart).performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        val words = "${formatElevation(place.altitude)} high, ${formatDistance(place.meters)} from the start"
        rule.onNodeWithText(words).assertIsDisplayed()
        assertEquals(words, rule.onNode(chart).fetchSemanticsNode().config[SemanticsProperties.StateDescription])
    }

    @Test
    fun `a finger on the climb chooses a place without moving the climb`() {
        showDetails(walk(long))
        val before = rule.onNode(chart).fetchSemanticsNode().boundsInRoot
        rule.onNode(chart).performTouchInput { click(center) }
        rule.onNodeWithText("from the start", substring = true).assertIsDisplayed()
        assertEquals(before, rule.onNode(chart).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun `without heights there is no climb, and the page does not claim that it was flat`() {
        showDetails(walk(long) { null })
        rule.onAllNodes(chart).assertCountEquals(0)
        rule.onNode(hasText("Elevation gain") and hasText("–")).assertIsDisplayed()
        rule.onNodeWithText("Export GPX").assertIsDisplayed()
    }
}
