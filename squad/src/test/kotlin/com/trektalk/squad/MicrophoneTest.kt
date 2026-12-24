package com.trektalk.squad

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.squad.view.components.Microphone
import com.trektalk.squad.view.components.rememberMicrophone
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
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

private const val TITLE = "Allow the microphone?"

/** The question before Android's own, for live talk and for voice messages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class MicrophoneTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication()
    private val done = mutableListOf<String>()
    private var microphone: Microphone? = null

    /** Stands for Android's own question. */
    private val android = object : ActivityResultRegistryOwner {
        val asked = mutableListOf<Int>()
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                asked += requestCode
            }
        }
    }

    private fun show(content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                TrekTalkTheme(content = content)
            }
        }
        rule.waitForIdle()
    }

    private fun showAlone() = show { microphone = rememberMicrophone({ SosStandIn(it) }) { done += "refused" } }

    private fun ask(): Boolean {
        var isAllowed = true
        rule.runOnIdle { isAllowed = microphone!!.isAllowed() }
        rule.waitForIdle()
        return isAllowed
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun answer(isAllowed: Boolean) {
        rule.runOnIdle { android.activityResultRegistry.dispatchResult(android.asked.last(), isAllowed) }
        rule.waitForIdle()
    }

    @Test
    fun `Android asks only after a tap on Allow`() {
        showAlone()
        assertFalse(ask())
        rule.onNodeWithText(TITLE).assertExists()
        assertTrue(android.asked.isEmpty())
        tap("Cancel")
        rule.onNodeWithText(TITLE).assertDoesNotExist()
        assertTrue(android.asked.isEmpty())
        ask()
        tap("Allow")
        rule.onNodeWithText(TITLE).assertDoesNotExist()
        assertEquals(1, android.asked.size)
        answer(isAllowed = true)
        assertTrue(done.isEmpty())
    }

    @Test
    fun `after a refusal the sheet leads to the settings`() {
        showAlone()
        ask()
        tap("Allow")
        answer(isAllowed = false)
        assertEquals(listOf("refused"), done)
        ask()
        rule.onNodeWithText("Allow").assertDoesNotExist()
        tap("Open settings")
        assertEquals(1, android.asked.size)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun `the sheet goes when the microphone was allowed in the settings meanwhile`() {
        showAlone()
        ask()
        rule.onNodeWithText(TITLE).assertExists()
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        rule.onNodeWithText(TITLE).assertDoesNotExist()
        assertTrue(ask())
    }

    @Test
    fun `in a chat, nothing is recorded by itself after the answer`() {
        show {
            ChatScreen(
                "trek", asha, talked, ChatSounds(), null, SquadActions(),
                ChatActions(onRecord = { done += "record $it" }), { SosStandIn(it) }, { done += it },
            )
        }
        val key = rule.onNodeWithContentDescription("Record a voice message")
        key.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        tap("Allow")
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        answer(isAllowed = true)
        assertTrue(done.isEmpty())
        key.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("record true"), done)
    }
}
