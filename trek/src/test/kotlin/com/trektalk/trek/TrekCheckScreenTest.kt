package com.trektalk.trek

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Otherwise texts have no real width.
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class TrekCheckScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private var open by mutableIntStateOf(2)
    private val done = mutableListOf<String>()
    private val battery = Intent("battery")

    private fun show() = rule.setContent {
        TrekTalkTheme {
            TrekCheckScreen(
                listOf(
                    Check(R.string.check_battery_setting, open < 1, R.string.check_battery_setting_advice, battery),
                    Check(R.string.check_location, true, R.string.check_location_advice, Intent("location")),
                    Check(R.string.check_battery_level, open < 2, R.string.check_battery_level_advice, null),
                ),
                onSettings = { done += checkNotNull(it.action) },
            )
        }
    }

    private fun find(what: SemanticsMatcher) = rule.onNode(what).also {
        rule.onNode(hasScrollAction()).performScrollToNode(what)
        it.assertIsDisplayed()
    }

    private fun stateOf(title: String) =
        find(hasText(title)).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun `an open point leads to its settings, and a ready one is only named`() {
        show()
        find(hasText("1 of 3 ready"))
        assertEquals("To fix", stateOf("Battery setting"))
        assertEquals("To fix", stateOf("Battery level"))
        assertEquals("Ready", stateOf("Precise location"))
        find(hasContentDescription("Open settings: Battery setting")).performClick()
        // Nothing in Android's settings charges a battery.
        rule.onNode(hasContentDescription("Open settings: Battery level")).assertDoesNotExist()
        rule.onNode(hasContentDescription("Open settings: Precise location")).assertDoesNotExist()
        assertEquals(listOf("battery"), done)
        // It is in Profile, and once is enough.
        rule.onNode(hasText("Privacy")).assertDoesNotExist()
    }

    @Test
    fun `a point that was fixed moves to the ready ones`() {
        show()
        open = 0
        rule.waitForIdle()
        find(hasText("Ready to go"))
        assertEquals("Ready", stateOf("Battery setting"))
    }

    @Test
    fun `the page about privacy names everybody who gets something`() {
        rule.setContent { TrekTalkTheme { PrivacyScreen() } }
        rule.onNodeWithText("No account").assertIsDisplayed()
        for (title in listOf("On this phone", "What your squad sees", "On the server", "Map", "Deleting")) {
            find(hasText(title))
        }
    }
}
