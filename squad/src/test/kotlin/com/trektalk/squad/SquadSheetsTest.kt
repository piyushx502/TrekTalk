package com.trektalk.squad

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.OfferedInvite
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.leaveTexts
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import com.trektalk.squad.view.screens.rememberBattery
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** With a text field in a window of its own, Robolectric only comes to rest on a screen this narrow. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp-h700dp-notnight-xhdpi")
class SquadSheetsTest {
    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val news = SquadNews()
    private val done = mutableListOf<String>()
    private var state by mutableStateOf(asha)

    /** The squad whose chat is open, or null for the list. */
    private var chatOf: String? = null
    private var looked: PictureChange? = null

    /** Stands in for the app of the phone that shows its photos. */
    private val photos = object : ActivityResultRegistryOwner {
        val asked = mutableListOf<Int>()
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                asked += requestCode
            }
        }
    }

    private val actions = SquadActions(
        onCreate = { name, _ ->
            done += "create $name"
            news.created = "family"
        },
        onLook = { roomId, name, _, change ->
            done += "look $roomId $name"
            looked = change
        },
        onDetails = { done += "details $it" },
    )

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
    }

    @Composable
    private fun Screen() = CompositionLocalProvider(LocalActivityResultRegistryOwner provides photos) {
        TrekTalkTheme {
            val roomId = chatOf
            if (roomId == null) {
                SquadScreen(state, VoiceState(), listed, actions, { SosStandIn(it) }, news = news)
            } else {
                ChatScreen(
                    roomId, state, talked, ChatSounds(), null, actions, ChatActions(), { SosStandIn(it) }, {},
                    news = news,
                )
            }
        }
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** In a chat, a tap on its name opens the details. */
    private fun open(name: String) {
        rule.onNode(hasText(name) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun openLook() {
        open("Sahyadri group")
        rule.onAllNodes(hasText("Sahyadri group") and hasClickAction()).onLast()
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Name and picture").assertExists()
    }

    // After the app was closed behind the photos

    /** After the restart, the squads are read a moment later than the screen is there. */
    private fun restartable() = StateRestorationTester(rule).apply {
        var starts = 0
        setContent {
            remember { if (starts++ > 0) state = SquadState(name = "Asha", isKnown = false) }
            Screen()
        }
    }

    @Test
    fun `a new name and the chosen photo are still there after a restart`() {
        chatOf = "trek"
        val turn = restartable()
        openLook()
        // The other field is that of the chat below.
        rule.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("Kumaon")
        tap("Choose a photo")
        val file = folder.newFile("photo.png").apply { writeBytes(stripes(300, 200)) }
        turn.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithText("Name and picture").assertDoesNotExist()
        rule.runOnUiThread {
            val result = Intent().setData(Uri.fromFile(file))
            photos.activityResultRegistry.dispatchResult(photos.asked.last(), Activity.RESULT_OK, result)
        }
        state = asha
        rule.waitForIdle()
        assertFalse("details null" in done.drop(1))
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Remove photo").fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasSetTextAction() and hasText("Kumaon")).assertExists()
        tap("Save")
        assertEquals("look trek Kumaon", done.last())
        assertTrue(looked is PictureChange.New)
    }

    @Test
    fun `after a restart the details of a squad that is gone do not open`() {
        chatOf = "family"
        val turn = restartable()
        open("Family")
        turn.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertEquals("details family", done.last())
        state = asha.copy(squads = listOf(trek))
        rule.waitForIdle()
        assertEquals("details null", done.last())
        rule.onNodeWithText("Leave squad").assertDoesNotExist()
    }

    @Test
    fun `the own battery is read again each time the details open`() {
        var detailsOf by mutableStateOf<String?>(null)
        var shown: Int? = null
        var battery: BatteryManager? = null
        rule.setContent {
            battery = LocalContext.current.getSystemService(BatteryManager::class.java)
            shown = rememberBattery(detailsOf)
        }
        for (percent in listOf(90, 15)) {
            rule.runOnIdle {
                shadowOf(battery).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, percent)
                detailsOf = "trek"
            }
            rule.runOnIdle {
                assertEquals(percent, shown)
                detailsOf = null
            }
        }
    }

    // Creating

    @Test
    fun `a second tap while the sheet sinks makes no second squad`() {
        state = SquadState(name = "Asha")
        rule.setContent { Screen() }
        rule.waitForIdle()
        tap("Create a squad")
        rule.onNode(hasSetTextAction()).performTextReplacement("Kumaon")
        rule.mainClock.autoAdvance = false
        val key = rule.onNodeWithText("Create squad")
        key.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(200)
        key.assertIsNotEnabled()
        rule.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(1, done.count { it.startsWith("create") })
        rule.onNodeWithText("Create squad").assertDoesNotExist()
        state = asha
        rule.waitForIdle()
        rule.onNodeWithText("Invite to Family").assertExists()
    }

    @Test
    fun `a squad that could not be shown does not close the sheet for the next one`() {
        news.created = "unknown"
        rule.setContent { Screen() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Create or join a squad").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        tap("Create a squad")
        rule.onNodeWithText("Create squad").assertExists()
    }

    // An offered invite

    @Test
    fun `an invite that could not be asked for is offered again, and no window stays`() {
        val offered = asha.copy(offered = Invite.create())
        var asked = 0
        var declined = 0
        var isOpen by mutableStateOf(true)
        rule.setContent {
            TrekTalkTheme {
                if (isOpen) {
                    OfferedInvite(
                        offered, onAsk = { asked++ },
                        onDecline = {
                            declined++
                            isOpen = false
                        },
                        sosButton = { SosStandIn(it) },
                    )
                }
            }
        }
        rule.waitForIdle()
        tap("Ask to join")
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        assertEquals(1, asked)
        assertEquals(0, declined)
        rule.onNodeWithText("Ask to join").assertIsDisplayed()
        tap("Cancel")
        assertEquals(1, declined)
        rule.onNodeWithText("Ask to join").assertDoesNotExist()
    }

    // The SOS button in a sheet

    @Test
    fun `the details stay as long as their SOS button is held`() {
        chatOf = "family"
        rule.setContent { Screen() }
        rule.waitForIdle()
        open("Family")
        SosTouch.began()
        state = asha.copy(squads = listOf(trek))
        rule.waitForIdle()
        rule.onNodeWithText("Leave squad").assertExists()
        SosTouch.ended()
        rule.waitForIdle()
        rule.onNodeWithText("Leave squad").assertDoesNotExist()
    }

    @Test
    fun `the sheet about a person stays too when this phone may no longer change them`() {
        chatOf = "trek"
        rule.setContent { Screen() }
        rule.waitForIdle()
        open("Sahyadri group")
        rule.onNode(hasText("Meera") and hasText("64", substring = true))
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        SosTouch.began()
        state = asha.copy(squads = listOf(trek.copy(role = Role.Member)))
        rule.waitForIdle()
        rule.onNodeWithText("Remove from squad").assertExists()
        SosTouch.ended()
        rule.waitForIdle()
        rule.onNodeWithText("Remove from squad").assertDoesNotExist()
    }

    // The page

    @Test
    fun `what is new at the top of the list can be seen at once`() {
        state = resting
        rule.setContent { Screen() }
        rule.onNodeWithText("On trek", useUnmergedTree = true).assertDoesNotExist()
        state = asha
        rule.onNodeWithText("On trek", useUnmergedTree = true).assertIsDisplayed()
        state = asha.copy(waitingNumber = "0821")
        rule.onNodeWithText("Waiting to be accepted", useUnmergedTree = true).assertIsDisplayed()
        state = resting.copy(squads = listOf(climbers) + (resting.squads - climbers))
        rule.onNodeWithText(climbers.look.name, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `the question before leaving says only what is true`() {
        var texts = emptyList<String>()
        var asked by mutableStateOf(family to resting)
        rule.setContent { texts = leaveTexts(asked.first, asked.second) }
        val back = "To come back, you need an invite and must be accepted again."
        val chat = "Its chat is deleted from this phone."
        rule.runOnIdle { assertEquals(listOf(back, chat, "You stay in your other squads."), texts) }
        asked = family to resting.copy(squads = listOf(family))
        rule.runOnIdle { assertEquals(listOf(back, chat), texts) }
        asked = family.copy(link = LinkState.SquadGone) to resting
        rule.waitForIdle()
        assertEquals(listOf("This squad no longer exists. Leaving takes it off your list.", chat), texts)
    }
}
