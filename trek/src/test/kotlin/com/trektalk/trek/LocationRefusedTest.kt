package com.trektalk.trek

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.view.components.LocationRefused
import com.trektalk.trek.view.components.PermissionExplanation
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
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class LocationRefusedTest {
    @get:Rule
    val rule = createComposeRule()

    private val steps = listOf(
        "1. Tap Open settings", "2. Permissions, then Location", "3. Choose While using the app",
        "4. Turn on Use precise location",
    )

    private fun showCards() = rule.setContent {
        TrekTalkTheme { LocationRefused(Modifier.verticalScroll(rememberScrollState())) }
    }

    private fun showPage(isLarge: Boolean) = rule.setContent {
        TrekTalkTheme {
            CompositionLocalProvider(LocalTabRoom provides WindowInsets(bottom = 117.dp)) {
                Box(Modifier.fillMaxSize()) {
                    val sos = if (isLarge) {
                        Modifier.size(124.dp, 64.dp)
                    } else {
                        Modifier.size(TouchSize.sos, TouchSize.sosHeight)
                    }
                    PermissionExplanation({ Box(it.then(sos).testTag("SOS")) }, true, {}, {})
                }
            }
        }
    }

    @Test
    fun `the refusal is announced as one piece, and only once`() {
        showCards()
        val isAnnounced = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        rule.onAllNodes(isAnnounced).assertCountEquals(1)
        rule.onNode(isAnnounced).assert(
            SemanticsMatcher("says all of it") { node ->
                node.config[SemanticsProperties.Text].map { it.text } ==
                    listOf("Location not allowed", "A trek needs your precise location.")
            },
        )
        rule.onAllNodes(isHeading()).assertCountEquals(2)
    }

    @Test
    fun `each step is read with its number as one item, from the first to the last`() {
        showCards()
        val tops = steps.map {
            rule.onNodeWithContentDescription(it).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
        assertEquals(tops.sorted(), tops)
        val described = SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)
        rule.onAllNodes(described, useUnmergedTree = true).assertCountEquals(steps.size)
    }

    @Test
    fun `the first step names the button as it is written on it`() {
        showPage(isLarge = false)
        val button = RuntimeEnvironment.getApplication().getString(com.trektalk.design.R.string.open_settings)
        rule.onNodeWithText(button).assertIsDisplayed()
        rule.onNodeWithContentDescription(steps.first()).assertExists()
        assertTrue(steps.first().endsWith(button))
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun `with very large text the whole first card is in sight and the title is beside SOS`() {
        RuntimeEnvironment.setFontScale(2f)
        showPage(isLarge = true)
        val card = rule.onNodeWithText("Location not allowed").getUnclippedBoundsInRoot()
        assertTrue(card.bottom <= rule.onNodeWithText("Allow").getUnclippedBoundsInRoot().top)
        val title = rule.onNodeWithText("Before your first trek").getUnclippedBoundsInRoot()
        val sos = rule.onNodeWithTag("SOS").getUnclippedBoundsInRoot()
        assertTrue(title.right <= sos.left)
        assertTrue(title.top < sos.bottom)
        assertTrue("The title takes ${title.height}", title.height <= 90.dp)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun `on a small phone with very large text no word is cut and every step can be reached`() {
        RuntimeEnvironment.setFontScale(2f)
        showPage(isLarge = true)
        for (step in steps) {
            val shown = rule.onNodeWithContentDescription(step).performScrollTo().assertIsDisplayed()
            assertTrue(shown.getUnclippedBoundsInRoot().width <= 320.dp)
        }
        val texts = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        for (node in rule.onAllNodes(texts, useUnmergedTree = true).fetchSemanticsNodes()) {
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action?.invoke(layouts)
            val text = layouts.firstOrNull() ?: continue
            val words = text.layoutInput.text.text
            for (line in 0 until text.lineCount - 1) {
                val end = text.getLineEnd(line)
                assertTrue("A word of \"$words\" is broken", words[end - 1].isWhitespace())
            }
        }
    }
}
