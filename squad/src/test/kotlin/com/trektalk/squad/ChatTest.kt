package com.trektalk.squad

import android.Manifest
import android.app.Application
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.center
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.Quote
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReactionCount
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.chat.ChatViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.ChatPlace
import com.trektalk.squad.view.components.RecordWays
import com.trektalk.squad.view.components.ReplyPull
import com.trektalk.squad.view.components.fitting
import com.trektalk.squad.view.components.markWords
import com.trektalk.squad.view.components.rememberChatPlace
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.actionsOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MANY = 10_000

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ChatTest {
    @get:Rule
    val rule = createComposeRule()

    private val done = mutableListOf<String>()
    private var chat by mutableStateOf(talked)
    private var state by mutableStateOf(asha)
    private var recording by mutableStateOf<Recording?>(null)
    private var sounds by mutableStateOf(ChatSounds(recording = { recording }))
    private var isShown by mutableStateOf(true)
    private var place: ChatPlace? = null

    private val actions = ChatActions(
        onSend = { done += "send $it" },
        onDraft = { text, isLeaving -> done += "draft $text $isLeaving" },
        onReply = { done += "reply ${it?.seq}" },
        onTryAgain = { done += "again ${it.seq}" },
        onReact = { id, reaction -> done += "react ${id.seq} $reaction" },
        onDeleteForMe = { done += "delete ${it.seq}" },
        onDeleteForAll = { done += "delete all ${it.seq}" },
        onPlayOrStop = { done += "play ${it.seq}" },
        onLookAt = { done += "look at ${it?.seq}" },
        onOnScreen = { done += "on screen $it" },
        onVisible = { done += "visible ${it?.seq}" },
        onRecord = { done += "record free $it" },
        record = RecordWays(
            onRelease = { done += "release" }, onLock = { done += "lock" }, onStop = { done += "stop" },
            onDiscard = { done += "discard" }, onSend = { done += "send voice" },
        ),
        onOpen = { done += "open $it" },
        onGone = { done += "gone" },
        onSos = { done += "sos ${it.name}" },
        onJoinTrek = { done += "join trek" },
    )

    private var asked = ReadBy(listOf(meera, ravi), listOf(tenzin))

    @Composable
    private fun Screen(at: MessageId? = null, direction: LayoutDirection = LayoutDirection.Ltr) =
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            TrekTalkTheme {
                if (isShown) {
                    ChatScreen(
                        "trek", state, chat, sounds, asked, SquadActions(), actions, { SosStandIn(it.testTag("SOS")) },
                        { done += "message $it" }, at = at, place = rememberChatPlace().also { place = it },
                    )
                }
            }
        }

    private fun show(at: MessageId? = null, direction: LayoutDirection = LayoutDirection.Ltr) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        rule.setContent { Screen(at, direction) }
        rule.waitForIdle()
    }

    private val hasLongClick = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun bubble(words: String) = rule.onNode(hasContentDescription(words, substring = true) and hasLongClick)

    private fun hold(words: String) {
        bubble(words).performTouchInput { longClick() }
        rule.waitForIdle()
    }

    private fun tap(text: String) {
        rule.onAllNodes(hasText(text) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private val field get() = rule.onNode(hasSetTextAction())
    private val microphone get() = rule.onNodeWithContentDescription("Record a voice message")

    // The trek of the squad

    @Test
    fun `the page of a chat passes on every way out of it`() {
        val here = Dispatchers.Unconfined
        val viewModel = ChatViewModel("trek", null, null, CoroutineScope(here), here)
        val ways = actionsOf(
            viewModel, { done += "back" }, { done += "open $it" }, { done += "gone" }, { done += "sos ${it.name}" },
            { done += "join trek" },
        )
        ways.onBack()
        ways.onOpen("other")
        ways.onGone()
        ways.onJoinTrek()
        assertEquals(listOf("back", "open other", "gone", "join trek"), done)
    }

    @Test
    fun `while a trek runs, the bar at the top leads to joining and to who is there`() {
        state = onTrek(trekOf(isMine = false), resting)
        show()
        rule.onNodeWithText("Trek is running").assertExists()
        rule.onNodeWithText("Meera, Ishaan").assertExists()
        tap("Join")
        assertTrue("join trek" in done)
        done.clear()
        tap("Trek is running")
        rule.onNodeWithText("Trek with Sahyadri group").assertExists()
        rule.onNode(hasText("Tenzin Wangchuk") and hasText("Not coming")).assertExists()
        tap("Join the trek")
        assertTrue("join trek" in done)
    }

    @Test
    fun `on the trek the bar counts, and offers nothing to join`() {
        state = onTrek(trekOf(isMine = true))
        show()
        rule.onNodeWithText("3 on the trek").assertExists()
        rule.onNodeWithText("Join").assertDoesNotExist()
        tap("3 on the trek")
        rule.onNodeWithText("Join the trek").assertDoesNotExist()
        state = onTrek(null)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(2_000)
        rule.onNodeWithText("3 on the trek").assertDoesNotExist()
    }

    @Test
    fun `without news for long, the bar never says that the trek is over`() {
        state = onTrek(trekOf(isMine = false, silentSince = now - 7_200), resting)
        show()
        rule.onNodeWithText("No news since", substring = true).assertExists()
        rule.onNodeWithText("There may be no signal.").assertExists()
    }

    // SOS

    @Test
    fun `the line of an SOS that goes on opens it, and one that is over does nothing`() {
        chat = chatOf(listOf(sosOf("Ravi", 21, over = true), sosOf("Meera", 24)))
        show()
        rule.onNode(hasText("Ravi is safe")).assert(!hasClickAction())
        val line = rule.onNode(hasText("Meera needs help") and hasClickAction())
        line.assert(hasText("Last sign: 1 min ago", substring = true))
        line.assert(!hasLongClick)
        line.performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(listOf("sos Meera"), done.filter { it.startsWith("sos") })
    }

    // Many messages

    @Test
    fun `of ten thousand messages only those in sight are built`() {
        chat = chatOf(List(MANY) { text(it + 1, if (it % 2 == 0) meera else me, "Number ${it + 1}", 0) })
        show()
        assertTrue(rule.onAllNodes(hasLongClick).fetchSemanticsNodes().size in 5..40)
        bubble("Number $MANY").assertIsDisplayed()
    }

    @Test
    fun `it opens at the first new message, below its line`() {
        chat = chatOf(List(60) { text(it + 1, meera, "Number ${it + 1}.", 0) }, newBefore = 31, unread = 30)
        show()
        rule.onNodeWithText("30 new messages").assertIsDisplayed()
        bubble("Number 31.").assertIsDisplayed()
        assertFalse("visible 60" in done)
        rule.onNodeWithContentDescription("To the newest message, 30 new").performClick()
        rule.waitForIdle()
        bubble("Number 60.").assertIsDisplayed()
        assertEquals("visible 60", done.last { it.startsWith("visible") })
    }

    @Test
    fun `it opens at the message that the search found`() {
        chat = chatOf(List(200) { text(it + 1, meera, "Number ${it + 1}.", 0) })
        show(at = idOf(50))
        bubble("Number 50.").assertIsDisplayed()
    }

    @Test
    fun `a new message moves the page only for whoever is at the end`() {
        val old = List(60) { text(it + 1, meera, "Number ${it + 1}.", 0) }
        chat = chatOf(old)
        show()
        chat = chatOf(old + text(61, ravi, "Number 61.", 0))
        rule.waitForIdle()
        bubble("Number 61.").assertIsDisplayed()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        rule.waitForIdle()
        val shown = place!!.list.firstVisibleItemIndex
        chat = chatOf(old + text(61, ravi, "Number 61.", 0) + text(62, ravi, "Number 62.", 0))
        rule.waitForIdle()
        assertEquals(shown + 1, place!!.list.firstVisibleItemIndex)
        chat = chatOf(
            old + text(61, ravi, "Number 61.", 0) + text(62, ravi, "Number 62.", 0) + text(63, me, "My own.", 0),
        )
        rule.waitForIdle()
        bubble("My own.").assertIsDisplayed()
    }

    // Writing

    @Test
    fun `send comes with the first letter, and the field is empty after it`() {
        show()
        rule.onNodeWithContentDescription("Send").assertDoesNotExist()
        field.performTextInput("  ")
        rule.onNodeWithContentDescription("Send").assertDoesNotExist()
        field.performTextInput("Hello")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Send").performClick()
        assertTrue("send   Hello" in done)
        field.assert(hasText(""))
    }

    @Test
    fun `the counter comes for the last 100 letters, and nothing is longer than 1000`() {
        show()
        field.performTextInput("a".repeat(899))
        rule.onNodeWithText("101 left").assertDoesNotExist()
        field.performTextInput("a")
        rule.onNodeWithText("100 left").assertExists()
        field.performTextInput("b".repeat(300))
        rule.onNodeWithText("0 left").assertExists()
        assertEquals("a".repeat(999), fitting(TextFieldValue("a".repeat(999) + "\uD83C\uDFD4")).text)
    }

    @Test
    fun `an unsent text comes back and is kept when the chat is left`() {
        chat = talked.copy(draft = "Half a")
        show()
        field.assert(hasText("Half a"))
        field.performTextReplacement("Half a sentence")
        isShown = false
        rule.waitForIdle()
        assertEquals("draft Half a sentence true", done.last { it.startsWith("draft") })
    }

    @Test
    fun `a chat that is left before it was read does not lose its draft`() {
        chat = ChatState()
        show()
        isShown = false
        rule.waitForIdle()
        assertTrue(done.none { it.startsWith("draft") })
    }

    // One message

    @Test
    fun `holding a message offers what is possible with it, and SOS stays where it is`() {
        show()
        val sos = rule.onNodeWithTag("SOS").getBoundsInRoot()
        hold("Yes, five minutes")
        for (text in listOf("Reply", "Copy", "Read by 2 of 3", "Delete for me", "Delete for everyone")) {
            rule.onNodeWithText(text).assertIsDisplayed()
        }
        assertEquals(sos, rule.onNodeWithTag("SOS").getBoundsInRoot())
        rule.onNodeWithTag("SOS").assertIsDisplayed()
        rule.onNodeWithContentDescription("Heart").performClick()
        assertTrue("react 2 Heart" in done)
        rule.waitForIdle()
        rule.onNodeWithText("Copy").assertDoesNotExist()
        hold("Path is wet")
        rule.onNodeWithText("Delete for everyone").assertDoesNotExist()
        rule.onNodeWithText("Read by 2 of 3").assertDoesNotExist()
        tap("Reply")
        assertTrue("reply 4" in done)
        hold("Live talk")
        rule.onNodeWithText("Copy").assertDoesNotExist()
    }

    /** Pulls the message by so much, past the slop that only begins the movement. */
    private fun pull(words: String, far: Dp) {
        bubble(words).performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(far.toPx(), 0f))
            up()
        }
        rule.waitForIdle()
    }

    @Test
    fun `a message is answered when it is pulled far enough, and not before`() {
        show()
        pull("Yes, five minutes", ReplyPull / 2)
        assertEquals(emptyList<String>(), done.filter { it.startsWith("reply") })
        pull("Yes, five minutes", ReplyPull + 8.dp)
        assertEquals(1, done.count { it.startsWith("reply") })
    }

    @Test
    fun `in a squad that was deleted, a pulled message is not answered`() {
        state = asha.copy(squads = listOf(trek.copy(link = LinkState.SquadGone)))
        show()
        pull("Yes, five minutes", ReplyPull + 8.dp)
        assertEquals(emptyList<String>(), done.filter { it.startsWith("reply") })
    }

    @Test
    fun `who read a message is not offered while nobody else is in the squad`() {
        asked = ReadBy(emptyList(), emptyList())
        show()
        hold("Yes, five minutes")
        rule.onNodeWithText("Reply").assertIsDisplayed()
        rule.onNodeWithText("Read by", substring = true).assertDoesNotExist()
    }

    @Test
    fun `in a squad that was deleted, a message can only be copied and deleted`() {
        state = asha.copy(squads = listOf(trek.copy(link = LinkState.SquadGone)))
        show()
        hold("Yes, five minutes")
        rule.onNodeWithText("Reply").assertDoesNotExist()
        rule.onNodeWithContentDescription("Heart").assertDoesNotExist()
        for (text in listOf("Copy", "Read by 2 of 3", "Delete for me", "Delete for everyone")) {
            rule.onNodeWithText(text).assertIsDisplayed()
        }
    }

    @Test
    fun `who has read a message is asked for only while it is held or its sheet is open`() {
        show()
        val lastLook = { done.last { it.startsWith("look at") } }
        hold("Yes, five minutes")
        assertEquals("look at 2", lastLook())
        rule.onNodeWithContentDescription("Heart").performClick()
        rule.waitForIdle()
        assertEquals("look at null", lastLook())
        hold("Yes, five minutes")
        tap("Read by 2 of 3")
        assertEquals("look at 2", lastLook())
    }

    @Test
    fun `choosing the own reaction again takes it away`() {
        val mine = listOf(ReactionCount(Reaction.Sun, listOf(me, meera)))
        chat = chatOf(listOf(message(1, ravi, ChatBody.Text("Good morning"), reactions = mine)))
        show()
        hold("Good morning")
        rule.onNodeWithContentDescription("Sun").assertIsSelected().performClick()
        assertTrue("react 1 null" in done)
    }

    @Test
    fun `a message is deleted only after a question`() {
        show()
        hold("Yes, five minutes")
        tap("Delete for everyone")
        rule.onNodeWithText("Delete this message for everyone?").assertExists()
        assertTrue(done.none { it.startsWith("delete") })
        tap("Delete")
        rule.waitForIdle()
        assertTrue("delete all 2" in done)
    }

    @Test
    fun `a failed message can be tried again, and a waiting one be taken back`() {
        chat = eventful
        show()
        // Nothing could bring back a sound that is missing.
        rule.onNodeWithText("The sound of this message is missing").assertExists()
        // The second one only waits for the allowance.
        val tryAgain = rule.onAllNodes(hasText("Try again") and hasClickAction())
        tryAgain.assertCountEquals(2)
        tryAgain[0].performClick()
        tryAgain[1].performClick()
        assertEquals(setOf("again 10", "again 11"), done.filter { it.startsWith("again") }.toSet())
        hold("We wait for you")
        rule.onNodeWithText("Reply").assertDoesNotExist()
        rule.onNodeWithContentDescription("Heart").assertDoesNotExist()
        tap("Delete")
        rule.onNodeWithText("Delete this message?").assertExists()
    }

    @Test
    fun `a tap on a quote goes to the message, or says that it is not here`() {
        val here = Quote(idOf(5), ravi, ChatBody.Text("Number 5."))
        val lost = Quote(idOf(99), ravi, ChatBody.Text("Lost"))
        chat = chatOf(
            List(80) { text(it + 1, ravi, "Number ${it + 1}.", 0) } +
                message(90, meera, ChatBody.Text("This one"), 0, quote = here) +
                message(91, meera, ChatBody.Text("That one"), 0, quote = lost),
        )
        show()
        rule.onNodeWithContentDescription("Answers Ravi: Lost").performClick()
        rule.waitForIdle()
        assertTrue("message Message not available" in done)
        rule.onNodeWithContentDescription("Answers Ravi: Number 5.").performClick()
        rule.waitForIdle()
        bubble("Ravi: Number 5.").assertIsDisplayed()
    }

    @Test
    fun `a screen reader hears who wrote, what, when and how far it got`() {
        show()
        val words = bubble("Yes, five minutes").fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        val own = words.single()
        assertTrue(own, own.startsWith("You: Yes, five minutes. "))
        assertTrue(own, own.endsWith("Read. Thumbs up from Meera, Ravi"))
        bubble("You: Voice message, 34 seconds").assert(hasContentDescription("Sent", substring = true))
        bubble("Ravi: Live talk, 12 seconds. New").assertExists()
        rule.onNodeWithContentDescription("Answers Meera: Water break at the big tree?").assertHasClickAction()
        rule.onNodeWithContentDescription("Thumbs up from Meera, Ravi").assertHasClickAction()
        rule.onNodeWithContentDescription("Play, Live talk, 12 seconds").performClick()
        assertEquals("play 3", done.last())
    }

    // Voice

    @Test
    fun `lifting the finger sends, and sliding away or up does not`() {
        show()
        microphone.performTouchInput { down(center) }
        assertEquals("record free false", done.last())
        recording = Recording("trek", 1, 0.5f, isLocked = false, isStopped = false)
        rule.onNodeWithText("Slide to cancel").assertExists()
        microphone.performTouchInput { up() }
        assertEquals("release", done.last())
        recording = null
        microphone.performTouchInput {
            down(center)
            moveBy(Offset(-130.dp.toPx(), 0f))
            up()
        }
        assertEquals("discard", done.last())
        microphone.performTouchInput {
            down(center)
            moveBy(Offset(0f, -90.dp.toPx()))
            up()
        }
        assertEquals("lock", done.last())
        assertEquals(1, done.count { it == "release" })
    }

    @Test
    fun `in a language from right to left it is cancelled to the right`() {
        show(direction = LayoutDirection.Rtl)
        microphone.performTouchInput {
            down(center)
            moveBy(Offset(-130.dp.toPx(), 0f))
        }
        assertEquals("record free false", done.last())
        microphone.performTouchInput { moveBy(Offset(260.dp.toPx(), 0f)) }
        assertEquals("discard", done.last())
    }

    @Test
    fun `a recording that something else stopped waits for an answer`() {
        show()
        microphone.performTouchInput { down(center) }
        recording = Recording("trek", 7, 0f, isLocked = false, isStopped = true)
        rule.waitForIdle()
        rule.onNodeWithText("Recorded 0:07", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Recorded").assertExists()
        assertFalse("release" in done)
        assertFalse("send voice" in done)
        // The finger still lies on the page.
        rule.onNodeWithContentDescription("Delete the recording").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("discard", done.last())
        rule.onNodeWithContentDescription("Send").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("send voice", done.last())
    }

    @Test
    fun `without holding, a screen reader can record too`() {
        show()
        microphone.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("record free true", done.last())
        recording = Recording("trek", 1, 0.5f, isLocked = true, isStopped = false)
        rule.onNodeWithContentDescription("Stop recording").performClick()
        assertEquals("stop", done.last())
    }

    @Test
    fun `the screen stays on only while a voice is recorded`() {
        var view: View? = null
        rule.setContent {
            view = LocalView.current
            Screen()
        }
        recording = Recording("trek", 1, 0.5f, isLocked = true, isStopped = false)
        rule.runOnIdle { assertTrue(view!!.keepScreenOn) }
        recording = recording?.copy(isStopped = true)
        rule.runOnIdle { assertFalse(view!!.keepScreenOn) }
    }

    @Test
    fun `while somebody talks live, recording and playing say why they wait`() {
        sounds = ChatSounds(voice = VoiceState(speaker = Speaker("Meera"), isBusy = true))
        show()
        microphone.performTouchInput { click() }
        rule.onNodeWithContentDescription("Play, Voice message, 34 seconds").performClick()
        assertEquals(2, done.count { it == "message Meera is talking" })
        assertTrue(done.none { it.startsWith("record") || it.startsWith("play") })
    }

    @Test
    fun `a recording that waits in another chat can be reached`() {
        sounds = ChatSounds(waitingIn = "family")
        show()
        tap("Your voice message to Family is not sent yet")
        assertEquals("open family", done.last())
    }

    // Around the messages

    @Test
    fun `below a sheet nothing counts as read`() {
        show()
        assertEquals("on screen true", done.last { it.startsWith("on screen") })
        rule.onNode(hasText("Sahyadri group") and hasClickAction()).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Leave squad").assertExists()
        assertEquals("on screen false", done.last { it.startsWith("on screen") })
    }

    @Test
    fun `the chat closes when the squad is gone, but not under a finger on SOS`() {
        show()
        SosTouch.began()
        state = asha.copy(squads = listOf(family))
        rule.waitForIdle()
        assertFalse("gone" in done)
        SosTouch.ended()
        rule.waitForIdle()
        assertTrue("gone" in done)
    }

    @Test
    fun `a request to join leads to the details`() {
        state = asha.copy(squads = listOf(trek.copy(requests = listOf(request("Bo")))))
        show()
        tap("Bo wants to join. Answer")
        rule.onNodeWithContentDescription("Accept Bo").assertExists()
    }

    @Test
    fun `an empty chat offers the invite only to somebody who is alone`() {
        chat = chatOf(emptyList())
        show()
        rule.onNodeWithText("Say hello to your squad").assertExists()
        rule.onNodeWithText("Invite with a QR code").assertDoesNotExist()
        state = asha.copy(squads = listOf(trek.copy(members = emptyList())))
        rule.onNodeWithText("Invite with a QR code").assertExists()
    }

    @Test
    fun `the first line promises only what the server keeps`() {
        show()
        rule.onNodeWithText("Messages are deleted after 15 days").assertExists()
        chat = talked.copy(isServerOld = true)
        rule.onNodeWithText("Messages are deleted after 15 days").assertDoesNotExist()
        rule.onNodeWithText("A phone that is offline for 24 hours can miss some", substring = true).assertExists()
    }

    @Test
    fun `the words that were found are marked and in sight`() {
        val marked = markWords("The old bridge", "BRIDGE old", Color.Black)
        assertEquals(listOf("bridge", "old"), marked.spanStyles.map { marked.text.substring(it.start, it.end) })
        val far = markWords("word ".repeat(100) + "bridge", "bridge", Color.Black).text
        assertTrue(far, far.length < 40 && far.endsWith("bridge") && far.startsWith("…"))
    }
}
