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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.NoticeSheet
import com.trektalk.squad.view.components.OfferedInvite
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.rememberMicrophone
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import java.io.File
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
    private var isTalk by mutableStateOf(false)

    private fun show() {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        val state = asha.copy(squads = listOf(long, family))
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                TrekTalkTheme {
                    if (isChat) {
                        ChatScreen(
                            "trek", state, talked, ChatSounds(), null, SquadActions(), ChatActions(),
                            { SosStandIn(it.testTag("SOS")) }, {}, news = news,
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
        rule.onNode(hasText(LONG_NAME) and hasClickAction()).performSemanticsAction(SemanticsActions.OnLongClick)
        rule.waitForIdle()
        check("options")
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
            arrayOf<Any>("rtl", "w390dp-h844dp-notnight-xhdpi", 1f, LayoutDirection.Rtl),
            arrayOf<Any>("sideways-rtl", "w800dp-h360dp-land-notnight-xhdpi", 1f, LayoutDirection.Rtl),
            arrayOf<Any>("tablet", "w1000dp-h800dp-land-notnight-xhdpi", 1f, LayoutDirection.Ltr),
        )
    }
}
