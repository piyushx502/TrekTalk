package com.trektalk.sos

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.sos.view.components.TextQuestionContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What is asked before Android asks. When it is asked is tested with the view model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TextQuestionTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `it explains the text and its cost, and can be refused`() {
        val done = mutableListOf<String>()
        rule.setContent { TrekTalkTheme { TextQuestionContent({ done += "go on" }, { done += "later" }) } }
        rule.onNodeWithText(
            "During an SOS, TrekTalk texts this person your position by itself. Your phone company may charge for it.",
        ).assertExists()
        rule.onNodeWithText("Not now").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Continue").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("later", "go on"), done)
    }
}
