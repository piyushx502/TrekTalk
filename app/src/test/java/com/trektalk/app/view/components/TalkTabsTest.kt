package com.trektalk.app.view.components

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook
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
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h800dp")
class TalkTabsTest {
    @get:Rule
    val rule = createComposeRule()

    private var look by mutableStateOf<TalkLook>(TalkLook.Ready)
    private var open by mutableStateOf<BottomNavOptions?>(BottomNavOptions.Trek)
    private var isSomeoneWaiting by mutableStateOf(false)
    private var direction = LayoutDirection.Ltr
    private val opened = mutableListOf<BottomNavOptions>()
    private val done = mutableListOf<String>()
    private var behind = 0

    private fun show() = rule.setContent {
        val turned = LocalLayoutDirection provides direction
        TrekTalkTheme {
            CompositionLocalProvider(turned) { Frame() }
        }
    }

    @Composable
    private fun Frame() {
        AppFrame(
            remember { SnackbarHostState() }, sosBars = {},
            tabs = { areBeside ->
                val add = { what: String -> { done += what } }
                val key = TalkKey(look, name(look), "act", add("start"), add("stop"), add("tap"))
                TalkTabs(open, isSomeoneWaiting, key, { opened += it }, areBeside)
            },
        ) { Box(Modifier.fillMaxSize().clickable { behind++ }) }
    }

    private fun name(look: TalkLook) = when (look) {
        TalkLook.Join -> "Join squad"
        TalkLook.Ready -> "Hold to talk"
        TalkLook.Busy -> "Channel busy"
        is TalkLook.Talking -> "Talking, ${look.secondsLeft} s left"
    }

    private fun node(description: String) = rule.onNodeWithContentDescription(description)
    private fun bounds(description: String) = node(description).getBoundsInRoot()

    @Test
    fun `two tabs stand on each side of Talk, and each opens its page`() {
        show()
        val inOrder = listOf("Trek", "Squad", "Hold to talk", "History", "Profile").map { bounds(it).left }
        assertEquals(inOrder.sorted(), inOrder)
        node("Trek").assertIsSelected()
        for (tab in listOf("Squad", "History", "Profile")) node(tab).performClick()
        assertEquals(listOf(BottomNavOptions.Squad, BottomNavOptions.History, BottomNavOptions.Profile), opened)
        val role = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        assertEquals(4, rule.onAllNodes(role).fetchSemanticsNodes().size)
    }

    private fun assertLargeEnough(leastTalk: Dp = 65.9.dp) {
        val window = rule.onRoot().getBoundsInRoot()
        for (part in listOf("Trek", "Squad", "Hold to talk", "History", "Profile")) {
            val area = bounds(part)
            assertTrue("$part: $area", area.width >= 47.9.dp && area.height >= 47.9.dp)
            assertTrue("$part: $area", area.left >= 0.dp && area.right <= window.right && area.bottom <= window.bottom)
        }
        assertTrue(bounds("Hold to talk").width >= leastTalk)
    }

    @Test
    fun `everything can be hit on a usual phone`() {
        show()
        assertLargeEnough()
        assertEquals(20f, (rule.onRoot().getBoundsInRoot().bottom - bounds("Trek").bottom).value, 0.5f)
    }

    @Test
    @Config(qualifiers = "w320dp-h560dp")
    fun `everything can be hit on a very small phone with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        assertLargeEnough()
    }

    @Test
    @Config(qualifiers = "w740dp-h360dp-land")
    fun `on its side the tabs stand below each other`() {
        show()
        assertLargeEnough()
        val inOrder = listOf("Trek", "Squad", "Hold to talk", "History", "Profile").map { bounds(it).top }
        assertEquals(inOrder.sorted(), inOrder)
        // Talk stands out towards the page.
        assertTrue(bounds("Hold to talk").right > bounds("Trek").right)
        node("Profile").performClick()
        assertEquals(listOf(BottomNavOptions.Profile), opened)
    }

    private fun assertApart() {
        val parts = listOf("Trek", "Squad", "Hold to talk", "History", "Profile")
        for (tab in BottomNavOptions.entries) {
            open = tab
            rule.waitForIdle()
            assertLargeEnough(leastTalk = 58.dp)
            // Whole pixels can lie one over the other.
            for ((above, below) in parts.zipWithNext()) {
                assertTrue("$tab: ${bounds(above)} ${bounds(below)}", bounds(above).bottom <= bounds(below).top + 1.dp)
            }
        }
        open = BottomNavOptions.Trek
        rule.waitForIdle()
    }

    /** 360 high, without a clock of 24. */
    @Test
    @Config(qualifiers = "w740dp-h336dp-land")
    fun `in a low window everything has its room, and the open tab its name`() {
        show()
        assertApart()
        assertTrue("${bounds("Trek")}", bounds("Trek").height > 60.dp)
    }

    /** Also without the line of the phone below. */
    @Test
    @Config(qualifiers = "w740dp-h312dp-land")
    fun `in a very low window the open tab still has its name`() {
        show()
        assertApart()
        assertTrue("${bounds("Trek")}", bounds("Trek").height > 60.dp)
    }

    @Test
    @Config(qualifiers = "w740dp-h290dp-land")
    fun `where no name fits, the container is not on the next tab`() {
        show()
        assertApart()
        assertTrue("${bounds("Trek")}", bounds("Trek").height in 50.dp..56.dp)
    }

    @Test
    fun `where people read from right to left the order is turned round`() {
        direction = LayoutDirection.Rtl
        show()
        assertLargeEnough()
        val inOrder = listOf("Profile", "History", "Hold to talk", "Squad", "Trek").map { bounds(it).left }
        assertEquals(inOrder.sorted(), inOrder)
    }

    @Test
    fun `the talk lasts as long as the finger lies on Talk`() {
        show()
        val before = bounds("Hold to talk")
        node("Hold to talk").performTouchInput { down(center) }
        assertEquals(listOf("start"), done)
        look = TalkLook.Talking(14)
        assertEquals(before, bounds("Talking, 14 s left"))
        node("Talking, 14 s left").performTouchInput { moveBy(Offset(0f, 15f)) }
        assertEquals(listOf("start"), done)
        node("Talking, 14 s left").performTouchInput { up() }
        assertEquals(listOf("start", "stop"), done)
    }

    @Test
    fun `sliding off Talk ends the talk`() {
        show()
        node("Hold to talk").performTouchInput {
            down(center)
            moveBy(Offset(0f, -4f * height))
        }
        assertEquals(listOf("start", "stop"), done)
    }

    @Test
    fun `opening another tab or turning the phone in the middle of a talk leaves no talk behind`() {
        show()
        node("Hold to talk").performTouchInput { down(center) }
        open = BottomNavOptions.History
        rule.waitForIdle()
        assertEquals(listOf("start"), done)
        node("Hold to talk").performTouchInput { cancel() }
        assertEquals(listOf("start", "stop"), done)
    }

    @Test
    fun `the tabs cannot be touched during a talk, and neither can what is behind the bar`() {
        show()
        val squad = bounds("Squad")
        look = TalkLook.Talking(9)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Squad").assertDoesNotExist()
        rule.onRoot().performTouchInput {
            click(Offset((squad.left + squad.width / 2).toPx(), (squad.top + squad.height / 2).toPx()))
        }
        assertEquals(0, opened.size)
        assertEquals(0, behind)
    }

    @Test
    fun `without a squad or while somebody talks, a tap records nothing`() {
        look = TalkLook.Join
        show()
        node("Join squad").performClick()
        look = TalkLook.Busy
        node("Channel busy").performClick()
        assertEquals(listOf("tap", "tap"), done)
    }

    @Test
    fun `a screen reader starts a talk with one tap and stops it with the next`() {
        show()
        node("Hold to talk").performSemanticsAction(SemanticsActions.OnClick)
        look = TalkLook.Talking(11)
        node("Talking, 11 s left").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("start", "stop"), done)
    }

    @Test
    fun `a screen reader hears that somebody waits`() {
        isSomeoneWaiting = true
        show()
        node("Squad. Someone is waiting to join").assertExists()
    }

    @Test
    fun `the touch areas are at the new tab at once`() {
        show()
        rule.mainClock.autoAdvance = false
        val closed = bounds("History").width
        open = BottomNavOptions.History
        repeat(4) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
        }
        assertTrue("${bounds("History").width} after $closed", bounds("History").width > closed)
        node("Squad").performClick()
        assertEquals(listOf(BottomNavOptions.Squad), opened)
    }
}
