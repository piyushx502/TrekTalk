package com.trektalk.history

import android.animation.ValueAnimator
import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.trektalk.design.components.OpenCard
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.view.components.Opening
import com.trektalk.history.view.components.SheetState
import com.trektalk.history.view.components.SheetStop
import com.trektalk.history.view.components.clockText
import com.trektalk.history.view.screens.HistoryScreen
import com.trektalk.history.view.screens.TrekDetailsScreen
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrekPeriod
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
import com.trektalk.shared.domain.trek.summary
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.TrekDetailsState
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val place = checkNotNull(card.placeOf(1L))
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
        rule.onNode(chart).performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        val words = "${formatElevation(place.altitude)} high, ${formatDistance(place.meters)} from the start, " +
            "at ${clockText(place.time)}"
        assertEquals(words, rule.onNode(chart).fetchSemanticsNode().config[SemanticsProperties.StateDescription])
    }

    @Test
    fun `a finger on the climb chooses a place without moving the climb`() {
        showDetails(walk(long))
        val before = rule.onNode(chart).fetchSemanticsNode().boundsInRoot
        rule.onNode(chart).performTouchInput { click(center) }
        assertTrue(rule.onNode(chart).fetchSemanticsNode().config.contains(SemanticsProperties.StateDescription))
        assertEquals(before, rule.onNode(chart).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun `without heights there is no climb, and the page does not claim that it was flat`() {
        showDetails(walk(long) { null })
        rule.onAllNodes(chart).assertCountEquals(0)
        for (name in listOf("Up", "Down", "Highest")) {
            rule.onNode(hasText(name) and hasText("–")).assertIsDisplayed()
        }
        rule.onAllNodes(hasText("Steep")).assertCountEquals(0)
        rule.onAllNodes(hasContentDescription(" higher", substring = true)).assertCountEquals(0)
    }

    private val details get() = rule.onNode(hasScrollAction())
    private val head get() = rule.onNodeWithText("Sunday, September 27")
    private fun top() = head.fetchSemanticsNode().boundsInRoot.top

    private fun showSheet(place: SheetState, view: TrekView = walk(long), onExport: () -> Unit = {}) = show {
        TrekDetailsScreen(TrekDetailsState(view), onExport, Dispatchers.Unconfined, place = place)
    }

    @Test
    fun `the sheet follows the finger and rests at its three stops`() {
        val place = SheetState()
        showSheet(place)
        val middle = top()
        head.performTouchInput { swipe(center, center - Offset(0f, 250f), 600) }
        rule.waitForIdle()
        assertEquals(SheetStop.High, place.stop)
        assertTrue(top() < middle - 100)
        head.performTouchInput { swipe(center, center + Offset(0f, 700f), 900) }
        rule.waitForIdle()
        assertEquals(SheetStop.Low, place.stop)
        assertTrue(top() > middle + 100)
        head.assertIsDisplayed()
    }

    @Test
    fun `a sheet that is caught on its way stays under the finger`() {
        val place = SheetState()
        showSheet(place)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Details").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(200)
        head.performTouchInput {
            down(center)
            moveBy(Offset(0f, viewConfiguration.touchSlop + 5f))
        }
        rule.mainClock.advanceTimeBy(100)
        assertTrue("${place.position}", place.position in 0.1f..0.9f)
        head.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(place.stop.ordinal.toFloat(), place.position)
    }

    @Test
    fun `a sheet that begins at its lowest stop shows the day and the distance`() {
        showSheet(SheetState(SheetStop.Low))
        head.assertIsDisplayed()
        rule.onNodeWithText("12.61", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a tap on the handle and a screen reader move the sheet too`() {
        val place = SheetState()
        showSheet(place)
        val handle = rule.onNodeWithContentDescription("Details")
        handle.performClick()
        rule.waitForIdle()
        assertEquals(SheetStop.High, place.stop)
        val actions = handle.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Show more of the map"), actions.map { it.label })
        rule.runOnIdle { actions.single().action() }
        rule.waitForIdle()
        assertEquals(SheetStop.Low, place.stop)
    }

    @Test
    fun `a kilometre is shown on the map with its row in sight, and a second tap ends it`() {
        val place = SheetState(SheetStop.High)
        showSheet(place)
        val row = rule.onNode(hasContentDescription("Kilometre 2,", substring = true))
        details.performScrollToNode(hasContentDescription("Kilometre 4,", substring = true))
        row.performClick()
        rule.waitForIdle()
        assertEquals(SheetStop.Middle, place.stop)
        row.assertIsSelected().assertIsDisplayed()
        row.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        row.assertIsNotSelected()
    }

    @Test
    fun `a place on the climb and a kilometre are never marked together`() {
        showSheet(SheetState(SheetStop.High))
        val row = rule.onNode(hasContentDescription("Kilometre 1,", substring = true))
        row.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        row.assertIsSelected()
        details.performScrollToNode(chart)
        rule.onNode(chart).performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        rule.waitForIdle()
        rule.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun `the menu exports, and deletes only after a question`() {
        var exports = 0
        var deletions = 0
        show {
            TrekDetailsScreen(
                TrekDetailsState(walk(long)), onExport = { exports++ }, Dispatchers.Unconfined,
                onDelete = { deletions++ },
            )
        }
        rule.onAllNodes(hasText("Export GPX")).assertCountEquals(0)
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Export GPX").performClick()
        rule.waitForIdle()
        assertEquals(1, exports)
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Delete trek").performClick()
        rule.onNodeWithText("Delete this trek? It cannot be brought back.").assertIsDisplayed()
        rule.onNodeWithText("Keep").performClick()
        rule.waitForIdle()
        assertEquals(0, deletions)
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Delete trek").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertEquals(1, deletions)
    }

    @Test
    fun `a trek that is not over cannot be deleted`() {
        showDetails(walk(long.copy(endedAt = null)))
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Export GPX").assertIsDisplayed()
        rule.onAllNodes(hasText("Delete trek")).assertCountEquals(0)
    }

    @Test
    fun `a filter stays in sight until its cross, and says when there is nothing`() {
        val chosen = mutableListOf<TrekPeriod?>()
        val all = listOf(long.finished(points = 20))
        val none = HistoryState(all, TrekPeriod.ThisYear, emptyList())
        show { HistoryScreen(none, onOpen = {}, onPeriod = { chosen += it }) }
        rule.onNodeWithText("No treks in this time").assertIsDisplayed()
        rule.onNodeWithContentDescription("Show all treks, not only This year").performClick()
        rule.onNodeWithContentDescription("Show treks of").performClick()
        rule.onNodeWithText("This month").performClick()
        rule.waitForIdle()
        assertEquals(listOf(null, TrekPeriod.ThisMonth), chosen)
    }

    @Test
    fun `the way back and the details can be used at once`() {
        rule.mainClock.autoAdvance = false
        showSheet(SheetState())
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithContentDescription("Details").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(1_000)
        assertTrue(rule.onNode(chart).fetchSemanticsNode().boundsInRoot.height > 0)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNode(chart).performTouchInput { click(center) }
        assertTrue(rule.onNode(chart).fetchSemanticsNode().config.contains(SemanticsProperties.StateDescription))
    }

    /** The page in the middle of its opening. The clock stands still. */
    private fun showOpening(place: SheetState = SheetState()): Opening {
        val opening = Opening()
        rule.mainClock.autoAdvance = false
        show {
            val state = TrekDetailsState(walk(long))
            TrekDetailsScreen(state, {}, Dispatchers.Unconfined, place = place, opening = opening)
        }
        while (opening.drawn < 0.2f) rule.mainClock.advanceTimeBy(100)
        return opening
    }

    @Test
    fun `a finger that slides along the climb leads the mark, and the opening goes on`() {
        val opening = showOpening()
        val before = opening.drawn
        rule.onNode(chart).performTouchInput {
            down(centerLeft + Offset(20f, 0f))
            repeat(10) {
                moveBy(Offset(12f, 0f))
                rule.mainClock.advanceTimeBy(20)
            }
        }
        assertTrue("${opening.drawn} after $before", opening.drawn in before..0.6f)
        assertTrue(opening.isRunning && !opening.isHurried)
        val config = rule.onNode(chart).fetchSemanticsNode().config
        assertTrue("the place is chosen", config.contains(SemanticsProperties.StateDescription))
        rule.mainClock.advanceTimeBy(400)
        assertEquals("the finger leads the mark", 0.3f, checkNotNull(opening.mark(0.3f)), 0.001f)
        rule.onNode(chart).performTouchInput { up() }
        assertTrue(opening.drawn < 1f)
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals(1f, opening.drawn)
        assertFalse(opening.isRunning)
    }

    @Test
    fun `the sheet and the details can be moved during the opening`() {
        val place = SheetState()
        val opening = showOpening(place)
        val before = opening.drawn
        head.performTouchInput { swipe(center, center - Offset(0f, 250f), 300) }
        details.performTouchInput { swipe(center, center - Offset(0f, 200f), 200) }
        rule.mainClock.advanceTimeBy(100)
        assertEquals(SheetStop.High, place.stop)
        assertTrue("${opening.drawn} after $before", opening.drawn > before && opening.drawn < 1f)
        assertTrue(opening.isRunning && !opening.isHurried)
    }

    @Test
    fun `a tap ends the opening softly`() {
        val opening = showOpening()
        val before = opening.drawn
        head.performTouchInput { click() }
        rule.mainClock.advanceTimeBy(100)
        assertTrue("not at once, ${opening.drawn}", opening.drawn > before && opening.drawn < 1f)
        rule.mainClock.advanceTimeBy(400)
        assertEquals(1f, opening.drawn)
        assertFalse(opening.isRunning)
    }

    @Test
    @Config(qualifiers = "w360dp-h560dp")
    fun `on a small phone every kilometre stays in sight below the map`() {
        for (number in listOf(4, 9)) {
            val row = hasContentDescription("Kilometre $number,", substring = true)
            if (number == 4) showSheet(SheetState(SheetStop.High))
            details.performScrollToNode(row)
            rule.onNode(row).performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            val place = rule.onNode(row).assertIsSelected().fetchSemanticsNode().boundsInRoot
            val whole = rule.onNode(row).fetchSemanticsNode().size.height
            assertEquals("nothing of it is cut off, $place", whole.toFloat(), place.height, 1f)
            assertTrue("$place", whole >= 48 && place.bottom <= rule.onRoot().fetchSemanticsNode().size.height)
        }
    }

    /** A trek whose details all fit at the highest stop, so the list can scroll only once the sheet comes down. */
    private fun tapsFourth() {
        val place = SheetState(SheetStop.High)
        showSheet(place, walk(long, points = 440))
        val row = rule.onNode(hasContentDescription("Kilometre 4,", substring = true))
        row.performClick()
        rule.waitForIdle()
        assertEquals(SheetStop.Middle, place.stop)
        val shown = row.assertIsSelected().fetchSemanticsNode()
        assertEquals("nothing is cut off", shown.size.height.toFloat(), shown.boundsInRoot.height, 1f)
        val room = details.fetchSemanticsNode().boundsInRoot
        assertTrue("${shown.boundsInRoot} in $room", shown.boundsInRoot.bottom <= room.bottom)
    }

    @Test
    fun `a tapped kilometre comes into sight while the sheet goes down`() = tapsFourth()

    @Test
    fun `without animations a tapped kilometre is in sight at once`() = withoutAnimations { tapsFourth() }

    /** What the phone's setting for its animations does. Tests have no other way to it. */
    private fun withoutAnimations(test: () -> Unit) {
        val scale = ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType)
        scale.invoke(null, 0f)
        try {
            assertTrue(!ValueAnimator.areAnimatorsEnabled())
            test()
        } finally {
            scale.invoke(null, 1f)
        }
    }

    @Test
    fun `a trek of a few metres has no kilometres`() {
        showSheet(SheetState(SheetStop.High), walk(trek(5, "2026-09-27T06:10", 0, 5), points = 8))
        rule.onAllNodes(hasText("Each kilometre")).assertCountEquals(0)
    }
}
