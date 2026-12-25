package com.trektalk.trek

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getAlignmentLinePosition
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.view.components.CompanyKey
import com.trektalk.trek.view.components.FinishButton
import com.trektalk.trek.view.components.InterruptedText
import com.trektalk.trek.view.components.MarkerCard
import com.trektalk.trek.view.components.RecordingFigures
import com.trektalk.trek.view.components.RecordingStatus
import com.trektalk.trek.view.components.RecordingTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val NO_CONNECTION = "No connection. Your trek is still being recorded."
private const val WAITING = "Recording. Waiting for GPS; this is faster under open sky."

/** So high that the sheet would grow with a longer message. */
private const val HIGH = "w800dp-h1256dp-xhdpi"

private const val OFF = "Location is off. Turn it on to continue recording."

/** The parts of the sheet while a trek is recorded, and what lies on the map then. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Otherwise texts have no real width.
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class TrekRecordingTest {
    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(358.dp)
    private var mode by mutableStateOf(TrackingMode.Endurance)
    private var isGpsOn by mutableStateOf(true)
    private var hasPosition by mutableStateOf(true)
    private var isSquadUnreachable by mutableStateOf(false)
    private var isSosActive by mutableStateOf(false)
    private var distance by mutableStateOf(8_440.0)
    private var up by mutableStateOf(665.0)
    private var millis by mutableLongStateOf(10_030_000L)

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        TrekTalkTheme { Box(Modifier.requiredWidth(width).testTag("part")) { content() } }
    }

    private fun height(): Dp {
        rule.waitForIdle()
        return rule.onNodeWithTag("part").getUnclippedBoundsInRoot().height
    }

    private fun showStatus() = show { RecordingStatus(mode, isGpsOn, hasPosition, isSquadUnreachable) }

    /** The heights of everything that the status can say. */
    private fun statusHeights(): Set<Dp> = buildSet {
        for (someMode in TrackingMode.entries) {
            for (isOn in listOf(true, false)) {
                for (isFound in listOf(true, false)) {
                    for (isLost in listOf(true, false)) {
                        mode = someMode
                        isGpsOn = isOn
                        hasPosition = isFound
                        isSquadUnreachable = isLost
                        add(height())
                    }
                }
            }
        }
    }

    @Test
    fun `the status has two lines, whatever it says`() {
        showStatus()
        assertEquals(setOf(40.dp), statusHeights())
    }

    @Test
    fun `with very large text the status takes only the room it needs, because the sheet is full anyway`() {
        RuntimeEnvironment.setFontScale(2f)
        width = 328.dp
        showStatus()
        val usual = height()
        assertTrue("$usual", usual < 80.dp)
        hasPosition = false
        assertTrue("${height()}", height() > usual)
    }

    @Test
    @Config(qualifiers = HIGH)
    fun `in a very high window the status keeps its height with large text too`() {
        RuntimeEnvironment.setFontScale(2f)
        showStatus()
        for (narrow in listOf(358, 328, 280)) {
            width = narrow.dp
            val heights = statusHeights()
            assertEquals("$heights at $narrow", 1, heights.size)
            assertTrue(heights.single() >= 80.dp)
        }
    }

    @Test
    fun `the more important message is shown`() {
        showStatus()
        rule.onNodeWithText("Recording").assertExists()
        rule.onNodeWithText("Endurance").assertExists()
        isSquadUnreachable = true
        rule.onNodeWithText(NO_CONNECTION).assertExists()
        rule.onNodeWithText("Recording").assertExists()
        rule.onNodeWithText("Endurance").assertDoesNotExist()
        hasPosition = false
        rule.onNodeWithText(WAITING).assertExists()
        rule.onNodeWithText(NO_CONNECTION).assertDoesNotExist()
        isGpsOn = false
        rule.onNodeWithText(OFF).assertExists()
        rule.onNodeWithText(WAITING).assertDoesNotExist()
        rule.onNodeWithText("Recording").assertDoesNotExist()
    }

    @Test
    fun `a screen reader reads a message, but not the mode when the connection is back`() {
        val isRead = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        val isSilent = SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion)
        showStatus()
        rule.onNodeWithText("Recording").assert(isRead)
        rule.onNodeWithText("Endurance").assert(isSilent)
        isSquadUnreachable = true
        rule.onNodeWithText(NO_CONNECTION).assert(isRead)
        isGpsOn = false
        rule.onNodeWithText(OFF).assert(isRead)
        // What is only measured is not there for anybody.
        assertEquals(1, rule.onAllNodes(isRead).fetchSemanticsNodes().size)
    }

    @Composable
    private fun Figures() {
        RecordingFigures(distance, { millis })
        RecordingTiles(distance, up, { millis })
    }

    private fun showFigures() = show { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Figures() } }

    private fun bounds(text: String) = rule.onNodeWithText(text).getUnclippedBoundsInRoot()

    @Test
    fun `at the start the pace is a dash and nothing was climbed`() {
        distance = 0.0
        up = 0.0
        millis = 12_000
        showFigures()
        for ((label, value) in listOf(
            "Distance" to "0.00 km", "Time" to "0:00:12", "Average pace" to "–", "Up" to "0 m",
        )) {
            // Screen readers get both together.
            rule.onNodeWithText(label).assert(hasText(value))
        }
    }

    /** Where the letters of a text stand. */
    private fun line(text: String): Dp = rule.onNodeWithText(text, useUnmergedTree = true).run {
        getUnclippedBoundsInRoot().top + getAlignmentLinePosition(FirstBaseline)
    }

    @Test
    fun `the numbers and the tiles stand beside each other, and never move`() {
        showFigures()
        val height = height()
        val places = listOf("Distance", "Time", "Average pace", "Up").associateWith { bounds(it) }
        assertEquals(places.getValue("Distance").top, places.getValue("Time").top)
        assertEquals(places.getValue("Average pace").top, places.getValue("Up").top)
        assertEquals(places.getValue("Average pace").width, places.getValue("Up").width)
        assertTrue(places.getValue("Distance").bottom < places.getValue("Up").top)
        assertEquals("not on one line", line("8.44 km").value, line("2:47:10").value, 0.6f)
        assertEquals("the names below them", line("Distance").value, line("Time").value, 0.6f)
        val moments = listOf(0.0 to 0L, 60.0 to 9_000_000L, 9_999.0 to 35_999_000L, 123_456.0 to 400_000_000L)
        for ((meters, time) in moments) {
            distance = meters
            millis = time
            up = meters / 10
            assertEquals("$meters m", height, height())
            for ((label, place) in places) assertEquals("$label at $meters m", place.top, bounds(label).top)
        }
    }

    @Test
    fun `with large text the numbers and the tiles stand below each other`() {
        RuntimeEnvironment.setFontScale(2f)
        width = 328.dp
        showFigures()
        val parts = listOf("Distance", "Time", "Average pace", "Up").map { bounds(it) }
        for ((above, below) in parts.zipWithNext()) assertTrue("$above $below", above.bottom <= below.top)
        val height = height()
        distance = 123_456.0
        millis = 400_000_000
        assertEquals(height, height())
    }

    @Test
    fun `a second draws only the time again`() {
        var drawn = 0
        show {
            Column {
                SideEffect { drawn++ }
                Figures()
            }
        }
        rule.waitForIdle()
        val before = drawn
        millis += 1_000
        rule.onNodeWithText("2:47:11").assertExists()
        rule.onNodeWithText("19:48 /km").assertExists()
        millis += 60_000
        rule.onNodeWithText("19:55 /km").assertExists()
        assertEquals(before, drawn)
    }

    private fun checkFinish() {
        var finished = 0
        show { FinishButton({ finished++ }, isSosActive) }
        val height = height()
        rule.onNodeWithText("Finish trek").assertIsEnabled().performClick()
        assertEquals(1, finished)
        isSosActive = true
        assertEquals("an SOS moves nothing", height, height())
        rule.onNodeWithText("Finish trek").assertIsNotEnabled()
            .assert(hasText("You can finish the trek when your SOS is over.")).performClick()
        assertEquals(1, finished)
    }

    @Test
    fun `during an SOS the button to finish says why it cannot be used`() {
        checkFinish()
        assertEquals(TouchSize.button, height())
    }

    @Test
    fun `on a usual narrow phone the reason fits into the button`() {
        width = 328.dp
        checkFinish()
        assertEquals(TouchSize.button, height())
    }

    @Test
    fun `with very large text the button is higher only while it says the reason`() {
        RuntimeEnvironment.setFontScale(2f)
        width = 328.dp
        show { FinishButton({}, isSosActive) }
        assertEquals(72.dp, height())
        isSosActive = true
        assertTrue("${height()}", height() > 100.dp)
    }

    @Test
    @Config(qualifiers = HIGH)
    fun `in a very high window the button keeps room for the reason with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        width = 328.dp
        checkFinish()
    }

    @Test
    fun `without an SOS to wait for the button needs no room`() {
        RuntimeEnvironment.setFontScale(2f)
        width = 328.dp
        show { FinishButton({}, isSosActive = false, keepsRoom = false) }
        assertTrue("${height()}", height() < 80.dp)
    }

    @Test
    fun `an interrupted trek has a title`() {
        show { InterruptedText() }
        rule.onNodeWithText("Your trek was interrupted").assert(isHeading())
        rule.onNodeWithText("Recording stopped, but everything up to then is saved.").assertExists()
    }

    private fun checkCard() {
        var closed = 0
        val phone = TrackPoint(1, 1, 0, 32.2, 77.3, 5f, null, null, null)
        width = 242.dp
        show {
            Box(Modifier.requiredHeight(160.dp)) {
                MarkerCard(
                    Marker(1, "Meera", 32.2058, 77.3, null, 14, 0, MarkerLook.Fresh), Whereabouts(5, phone),
                    { closed++ },
                )
            }
        }
        val isRead = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        assertEquals(1, rule.onAllNodes(isRead).fetchSemanticsNodes().size)
        rule.onNodeWithText("Meera").assert(isRead).assert(isHeading())
        for (text in listOf("645 m from you", "Seen just now", "Battery 14%, low")) {
            val place = rule.onNodeWithText(text).performScrollTo().getBoundsInRoot()
            assertTrue("$text is cut: $place", place.width > 0.dp && place.height > 0.dp)
        }
        rule.onNodeWithContentDescription("Close").performScrollTo().assertHeightIsAtLeast(TouchSize.least)
            .performClick()
        assertEquals(1, closed)
    }

    @Test
    fun `the card of a person fits beside SOS`() = checkCard()

    @Test
    fun `the card of a person scrolls with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        checkCard()
    }

    private var canChange by mutableStateOf(true)
    private var changes = 0

    private fun showKey(name: String) = show {
        val company = company(TrekCompany.OneSquad("9")).let { it.copy(squads = it.squads + squad("9", name, 4)) }
        CompanyKey(company, canChange, { changes++ })
    }

    @Test
    fun `the name of the squad can be changed, but not during an SOS`() {
        showKey("Hill friends")
        assertEquals(52.dp, height())
        rule.onNodeWithContentDescription("Trekking with: Hill friends. Change").assertIsEnabled().performClick()
        assertEquals(1, changes)
        canChange = false
        rule.onNodeWithContentDescription("Trekking with: Hill friends").assertIsNotEnabled().performClick()
        assertEquals(1, changes)
    }

    @Test
    fun `with large text the name of the squad takes two lines at most`() {
        RuntimeEnvironment.setFontScale(2f)
        width = 222.dp
        showKey("The very long name of a squad that nobody could ever read in full")
        assertTrue("${height()}", height() in 80.dp..100.dp)
    }
}
