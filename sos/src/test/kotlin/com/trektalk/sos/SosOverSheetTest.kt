package com.trektalk.sos

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.SosOnPage
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.sos.view.components.HeldButton
import com.trektalk.sos.view.components.SosHold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The real SOS button over a sheet: always at its place on the page, and never lost while it is held. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class SosOverSheetTest {
    private var isOpen by mutableStateOf(false)
    private var room by mutableStateOf(200.dp)
    private var top by mutableStateOf(16.dp)
    private var sent = 0
    private val messages = mutableListOf<String>()
    private val next = SosHold(SosAudience.AllSquads, squadCount = 5)

    private fun check(test: ComposeUiTest.() -> Unit) = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            TrekTalkTheme {
                Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = top), Alignment.TopEnd) {
                    SosOnPage { HeldButton(next, onSend = { sent++ }, onMessage = { messages += it }) }
                }
                if (isOpen) {
                    PageSheet(
                        "Question", { isOpen = false },
                        sosButton = { HeldButton(next, onSend = { sent++ }, onMessage = { messages += it }, it) },
                    ) { Text("Answer", Modifier.height(room)) }
                }
            }
        }
        mainClock.advanceTimeByFrame()
        test()
    }

    private val ComposeUiTest.buttons get() = onAllNodes(hasContentDescription("SOS", substring = true))
    private val ComposeUiTest.places: List<Rect> get() = buttons.fetchSemanticsNodes().map { it.boundsInWindow }

    private fun ComposeUiTest.change(millis: Long, change: () -> Unit) {
        change()
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeBy(millis)
    }

    private fun ComposeUiTest.open(millis: Long = 1_000) {
        change(millis) { isOpen = true }
        assertEquals(2, places.size)
    }

    private fun ComposeUiTest.press() = buttons.onLast().performTouchInput { down(center) }
    private fun ComposeUiTest.letGo() = buttons.onLast().performTouchInput { up() }
    private fun ComposeUiTest.countOf(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().size

    @Test
    fun `it is exactly where the button of the page is, also with large text`() {
        for (scale in listOf(1f, 1.3f, 2f)) {
            RuntimeEnvironment.setFontScale(scale)
            isOpen = false
            check {
                open()
                assertEquals("text at $scale", places.first(), places.last())
            }
        }
    }

    @Test
    fun `a hold that starts while the sheet rises sends the SOS`() = check {
        open(millis = 150)
        press()
        val place = places.last()
        mainClock.advanceTimeBy(4_800)
        assertEquals(0, sent)
        assertEquals(place, places.last())
        mainClock.advanceTimeBy(400)
        assertEquals(1, sent)
        letGo()
        assertEquals("the touch did not close the sheet", 1, countOf("Question"))
    }

    @Test
    fun `nothing closes the sheet or moves the button while it is held`() = check {
        open()
        press()
        val place = places.last()
        change(500) { room = 600.dp }
        assertEquals("the sheet grows", place, places.last())
        change(500) { top = 90.dp }
        assertEquals("the page moves", place, places.last())
        onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(1_500)
        assertEquals(1, countOf("Question"))
        assertEquals(0, sent)
        mainClock.advanceTimeBy(2_700)
        assertEquals(1, sent)
        letGo()
        mainClock.advanceTimeBy(2_000)
        assertEquals("it closes after the finger is lifted", 0, countOf("Question"))
    }

    @Test
    fun `letting go too early is told in the sheet`() = check {
        open()
        press()
        mainClock.advanceTimeBy(500)
        letGo()
        mainClock.advanceTimeBy(500)
        assertEquals(0, sent)
        assertEquals("not behind the sheet", emptyList<String>(), messages)
        assertEquals(1, countOf("No SOS was sent. Hold for 5 seconds to call all your squads."))
    }

    @Test
    @Config(qualifiers = "w360dp-h250dp-xhdpi")
    fun `where there is hardly any room, the button is on top and can still be held`() = check {
        open()
        assertEquals(places.first(), places.last())
        press()
        mainClock.advanceTimeBy(5_200)
        assertEquals(1, sent)
        letGo()
        assertTrue(countOf("Question") == 1)
    }
}
