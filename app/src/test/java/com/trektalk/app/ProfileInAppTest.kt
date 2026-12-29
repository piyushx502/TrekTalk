package com.trektalk.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Profile and the pages behind it, in the whole app. Only the map library is missing. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], application = StartedByTest::class, qualifiers = "w390dp-h800dp", shadows = [NoMapLibrary::class],
    instrumentedPackages = ["com.trektalk.app.map"],
)
class ProfileInAppTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private lateinit var app: ActivityScenario<MainActivity>

    @Before
    fun open() {
        app = ActivityScenario.launch(MainActivity::class.java)
        tab.performClick()
    }

    @After
    fun stop() {
        app.close()
        shadowOf(RuntimeEnvironment.getApplication().mainLooper).idle()
        stopApp()
    }

    private val tab get() = rule.onNode(
        hasContentDescription("Profile") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
    )

    private fun open(name: String) {
        val row = hasText(name) and hasClickAction()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(row)
        rule.onNode(row).performClick()
        rule.waitForIdle()
    }

    private fun back() {
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
    }

    @Test
    fun `Statistics and Settings open, and the arrow leads back to Profile`() {
        open("Statistics")
        rule.onNodeWithText("No treks yet").assertIsDisplayed()
        tab.assertIsSelected()
        back()
        open("Settings")
        rule.onNodeWithText("Tracking mode").assertIsDisplayed()
        open("About TrekTalk")
        back()
        rule.onNodeWithText("Tracking mode").assertIsDisplayed()
        back()
        rule.onNodeWithText("Statistics").assertIsDisplayed()
    }

    @Test
    fun `the tab leads from every page back to Profile`() {
        open("Settings")
        open("Privacy")
        tab.performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Statistics").assertIsDisplayed()
        open("Settings")
        rule.onNodeWithText("Tracking mode").assertIsDisplayed()
    }
}
