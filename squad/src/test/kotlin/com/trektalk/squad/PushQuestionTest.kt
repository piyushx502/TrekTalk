package com.trektalk.squad

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.squad.view.components.PushQuestionContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What is explained before Android asks. When it is asked is tested with the view model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PushQuestionTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `it explains what Google gets, and can be refused`() {
        val done = mutableListOf<String>()
        rule.setContent { TrekTalkTheme { PushQuestionContent({ done += "go on" }, { done += "later" }) } }
        rule.onNodeWithText(
            "Get an SOS and messages while TrekTalk is closed. Google delivers the signal, but cannot see who " +
                "writes or what.",
        ).assertExists()
        rule.onNodeWithText("Not now").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Continue").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("later", "go on"), done)
    }
}
