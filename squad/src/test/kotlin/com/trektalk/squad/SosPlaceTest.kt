package com.trektalk.squad

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.LayoutDirection
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.presentation.chat.SavingState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.ChatDrafts
import com.trektalk.squad.view.components.ChatPart
import com.trektalk.squad.view.components.ChatPhotos
import com.trektalk.squad.view.components.LeftChatSheet
import com.trektalk.squad.view.components.NoticeSheet
import com.trektalk.squad.view.components.OfferedInvite
import com.trektalk.squad.view.components.PhotoActions
import com.trektalk.squad.view.components.PhotoDraft
import com.trektalk.squad.view.components.PlaceSearch
import com.trektalk.squad.view.components.ReadyPhoto
import com.trektalk.squad.view.components.SaveWays
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.chatDrafts
import com.trektalk.squad.view.components.rememberMicrophone
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LONG_NAME = "Sahyadri weekend trekkers of Pune"

/** Opening a sheet must never move the SOS button, and no sheet may cover it. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SosPlaceTest(
    private val window: String, private val qualifiers: String, private val fontScale: Float,
    private val direction: LayoutDirection,
) {
    @get:Rule
    val rule = createComposeRule()

    private val news = SquadNews()
    private val long = trek.copy(look = trek.look.copy(name = LONG_NAME))
    private var isOffered by mutableStateOf(false)
    private var isTold by mutableStateOf(false)
    private var isChat by mutableStateOf(false)
    private var chat by mutableStateOf(talked)
    private var isTalk by mutableStateOf(false)
    private var isLeft by mutableStateOf(false)
    private var first: ChatPart? = null
    private var isOnTrek by mutableStateOf(false)
    private val saving = SaveWays(true, SavingState(List(4) { toSave(it, now) }))
    private var photos by mutableStateOf(
        ChatPhotos(
            PhotoActions(scenes(), onSave = { _, _ -> true }), saving, PlaceSearch(PlaceFinder.Result.Found(here)),
        ),
    )
    private var isSending by mutableStateOf(false)

    /** Photos that were chosen and are ready. */
    private val drafts by lazy {
        val folder = File("build/tmp/photos").apply { mkdirs() }
        val ready = List(5) {
            val file = File(folder, "sos$it.jpg").apply { writeBytes(scene(900, 1200)) }
            ReadyPhoto(file.absolutePath, 900, 1200, true, it + 1)
        }
        ChatDrafts(
            CoroutineScope(Dispatchers.Main), RuntimeEnvironment.getApplication(),
            PhotoDraft(ready, unreadable = listOf(6), words = TextFieldValue("Take the left path. ".repeat(15))),
        )
    }
    private val here get() = FoundPlace(18.5204, 73.8467, 12f, 0)

    private fun show() {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent {
            val state = asha.copy(
                squads = listOf(long.copy(trek = trekOf(isMine = false).takeIf { isOnTrek }), family),
            )
            CompositionLocalProvider(LocalLayoutDirection provides direction, LocalInspectionMode provides true) {
                TrekTalkTheme {
                    if (isChat) {
                        ChatScreen(
                            "trek", state, chat, ChatSounds(), null, SquadActions(), ChatActions(),
                            { SosStandIn(it.testTag("SOS")) }, {}, news = news, first = first, photos = photos,
                            drafts = if (isSending) drafts else chatDrafts("trek"),
                        )
                    } else {
                        SquadScreen(
                            state, VoiceState(), listed, SquadActions(), { SosStandIn(it.testTag("SOS")) }, news = news,
                        )
                    }
                    if (isOffered) {
                        OfferedInvite(
                            state.copy(offered = Invite.create()), {}, {}, { SosStandIn(it.testTag("SOS")) },
                        )
                    }
                    // The talk button stands on every page, so its question does too.
                    val microphone = rememberMicrophone({ SosStandIn(it.testTag("SOS")) }) { }
                    LaunchedEffect(isTalk) { if (isTalk) microphone.isAllowed() }
                    if (isLeft) {
                        LeftChatSheet(
                            LeftChat("left", LONG_NAME, 4), news, saving, {}, { SosStandIn(it.testTag("SOS")) }, {},
                        )
                    }
                    if (isTold) {
                        NoticeSheet(SquadNotice(Notice.Removed, LONG_NAME), {}, { SosStandIn(it.testTag("SOS")) })
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun tap(text: String) {
        rule.onAllNodes(hasText(text) and hasClickAction()).onLast()
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun openDetails() = tap(LONG_NAME)

    private fun tapSign(description: String) {
        rule.onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun buttons(): List<Rect> = rule.onAllNodesWithTag("SOS").fetchSemanticsNodes().map { it.boundsInWindow }

    private fun check(sheet: String) {
        picture(sheet)
        val places = buttons()
        assertTrue("$sheet has a button", places.size > 1)
        for (place in places) assertEquals("$sheet on $window", places.first(), place)
        val panes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        assertTrue("$sheet is there", panes.fetchSemanticsNodes().isNotEmpty())
        for (pane in panes.fetchSemanticsNodes()) {
            assertFalse("$sheet covers it on $window", pane.boundsInWindow.overlaps(places.first()))
            assertTrue("$sheet has room on $window", pane.size.height > 100 * pane.layoutInfo.density.density)
        }
    }

    /** The page and every window over it. */
    private fun picture(sheet: String) {
        val windows = rule.onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view.rootView }
        val all = Bitmap.createBitmap(windows[0].width, windows[0].height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { for (window in windows) window.draw(Canvas(all)) }
        val file = File("build/pictures/sos", "$sheet-$window.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `it keeps its place over the sheets of the plus button`() {
        show()
        tapSign("Create or join a squad")
        check("add")
        tap("Join with an invite")
        check("join")
    }

    @Test
    fun `it keeps its place over what a held row offers`() {
        show()
        val before = buttons()
        rule.onNode(hasText(LONG_NAME) and hasClickAction()).performSemanticsAction(SemanticsActions.OnLongClick)
        rule.waitForIdle()
        picture("options")
        // It is a menu on the page and no window of its own, so the page's button is the only one and stays put.
        assertEquals(1, before.size)
        assertEquals("options on $window", before, buttons())
        val pane = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).fetchSemanticsNode()
        assertFalse("options cover it on $window", pane.boundsInWindow.overlaps(before.first()))
        assertTrue("options have room on $window", pane.size.height > 100 * pane.layoutInfo.density.density)
    }

    @Test
    fun `it keeps its place over the question about the microphone`() {
        show()
        isTalk = true
        rule.waitForIdle()
        check("microphone-list")
        tap("Cancel")
        isChat = true
        rule.waitForIdle()
        tapSign("Record a voice message")
        check("microphone-chat")
    }

    @Test
    fun `it is at the same place in the list, in the search and in a chat`() {
        show()
        val place = buttons().single()
        tap("Search in chats")
        assertEquals("search on $window", place, buttons().single())
        isChat = true
        rule.waitForIdle()
        assertEquals("chat on $window", place, buttons().single())
    }

    @Test
    fun `it keeps its place over the details and the sheets on top of them`() {
        isChat = true
        show()
        openDetails()
        check("details")
        tapSign("Invite with a QR code")
        check("invite")
        tap("Done")
        tap("Leave squad")
        check("leave")
    }

    @Test
    fun `it keeps its place when a trek begins, and over who is on it`() {
        isChat = true
        show()
        val place = buttons().single()
        isOnTrek = true
        rule.waitForIdle()
        assertEquals("trek on $window", place, buttons().single())
        val join = rule.onNode(hasText("Join") and hasClickAction()).fetchSemanticsNode().boundsInWindow
        assertFalse("the bar is at SOS on $window", join.overlaps(place))
        tap("Trek is running")
        check("chat-trek")
    }

    @Test
    fun `it keeps its place over the ways to send a photo or a place`() {
        isChat = true
        show()
        tapSign("Add a photo or your place")
        check("chat-add")
        tap("My place")
        check("my-place")
    }

    @Test
    fun `it keeps its place over the questions about photos that would be lost`() {
        isChat = true
        first = ChatPart.SavePhotos
        show()
        check("soon")
        tap("Not now")
        openDetails()
        tap("Leave squad")
        check("leave-photos")
    }

    @Test
    fun `it keeps its place over the question after a removal`() {
        show()
        isLeft = true
        rule.waitForIdle()
        check("left")
    }

    @Test
    fun `it keeps its place over a photo and a place in full`() {
        isChat = true
        chat = chatOf(listOf(message(30, ravi, photo("The view"), 40)))
        show()
        val place = buttons().single()
        tapSign("Open the photo")
        picture("photo")
        assertEquals("photo on $window", place, buttons().single())
        tapSign("Back to the chat")
        chat = chatOf(listOf(message(32, ravi, camp, 42)))
        rule.waitForIdle()
        tapSign("Show it on the map")
        picture("place")
        assertEquals("place on $window", place, buttons().single())
    }

    @Test
    fun `it keeps its place over photos that are about to be sent, and all of that page can be reached`() {
        isChat = true
        isSending = true
        show()
        picture("sending")
        val sos = buttons().single()
        isSending = false
        rule.waitForIdle()
        assertEquals("sending on $window", buttons().single(), sos)
        isSending = true
        rule.waitForIdle()
        val large = rule.onNodeWithContentDescription("The chosen photo, large").fetchSemanticsNode()
        assertTrue("the photo on $window", large.boundsInRoot.height >= 70 * large.layoutInfo.density.density)
        assertWhole("Send 5 photos", sos)
        rule.onNodeWithContentDescription("Take this photo out").performScrollTo()
        assertWhole("Take this photo out", sos)
    }

    /** Whole in sight, and not below the SOS button. */
    private fun assertWhole(words: String, sos: Rect) {
        rule.waitForIdle()
        val node = rule.onNode(hasContentDescription(words) or (hasText(words) and hasClickAction()))
            .fetchSemanticsNode()
        val seen = node.boundsInRoot
        assertTrue("$words is cut on $window: $seen", seen.height >= node.size.height - 1)
        assertTrue("$words is cut on $window: $seen", seen.width >= node.size.width - 1)
        assertFalse("$words is covered on $window", seen.overlaps(sos))
    }

    @Test
    fun `the buttons of a photo in full are in sight at once`() {
        isChat = true
        chat = chatOf(listOf(message(30, ravi, photo("Take the left path at the bridge. ".repeat(25)), 40)))
        show()
        val sos = buttons().single()
        tapSign("Open the photo")
        picture("photo-words")
        assertWhole("Save", sos)
        assertWhole("Reply", sos)
    }

    @Test
    fun `it keeps its place over the sheet about a person`() {
        isChat = true
        show()
        openDetails()
        rule.onNode(hasText("Meera") and hasText("64", substring = true))
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        check("person")
        tap("Remove from squad")
        check("remove")
    }

    @Test
    fun `it keeps its place over an offered invite`() {
        show()
        isOffered = true
        rule.waitForIdle()
        rule.onNodeWithText("Ask to join").assertExists()
        check("offered")
    }

    @Test
    fun `it keeps its place over what became of a squad`() {
        show()
        isTold = true
        rule.waitForIdle()
        check("notice")
    }

    @Test
    fun `it stands still while a sheet rises and sinks`() {
        show()
        val place = buttons().single()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Create or join a squad").performSemanticsAction(SemanticsActions.OnClick)
        repeat(12) {
            rule.mainClock.advanceTimeBy(50)
            assertTrue("rising", buttons().all { it == place })
        }
        assertEquals(2, buttons().size)
        rule.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        repeat(12) {
            rule.mainClock.advanceTimeBy(50)
            assertTrue("sinking", buttons().all { it == place })
        }
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun windows() = listOf(
            arrayOf<Any>("light", "w390dp-h844dp-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("dark", "w390dp-h844dp-night-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("large", "w360dp-h740dp-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("small", "w320dp-h510dp-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("sideways", "w800dp-h360dp-land-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("sideways-large", "w800dp-h360dp-land-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("sideways-small-large", "w640dp-h360dp-land-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("low-large", "w360dp-h380dp-port-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("rtl", "w390dp-h844dp-notnight-xhdpi", 1f, LayoutDirection.Rtl),
            arrayOf<Any>("sideways-rtl", "w800dp-h360dp-land-notnight-xhdpi", 1f, LayoutDirection.Rtl),
            arrayOf<Any>("tablet", "w1000dp-h800dp-land-notnight-xhdpi", 1f, LayoutDirection.Ltr),
        )
    }
}
