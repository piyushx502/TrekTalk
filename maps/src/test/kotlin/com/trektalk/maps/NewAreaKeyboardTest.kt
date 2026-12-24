package com.trektalk.maps

import android.app.Application
import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.maps.view.screens.NewAreaScreen
import com.trektalk.shared.presentation.maps.OfflineMapsState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun View.openKeyboard(height: Int) {
    val type = WindowInsets.Type.ime()
    val insets = WindowInsets.Builder().setInsets(type, Insets.of(0, 0, 0, height)).setVisible(type, height > 0)
    dispatchApplyWindowInsets(insets.build())
}

/** Tells the screen that a keyboard of this [height] is open. The keyboard itself is not drawn. */
@Composable
internal fun Keyboard(height: Dp) {
    val view = LocalView.current
    val pixels = with(LocalDensity.current) { height.roundToPx() }
    LaunchedEffect(pixels) { view.openKeyboard(pixels) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h560dp")
class NewAreaKeyboardTest {
    @get:Rule
    val rule = createComposeRule()

    private var keyboard by mutableStateOf(0.dp)

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            TrekTalkTheme {
                NewAreaScreen(OfflineMapsState(), onCheck = {}, onCancelCheck = {}, onDownload = { _, _ -> })
                Keyboard(keyboard)
            }
        }
    }

    @Test
    fun `on a small phone the keyboard hides neither the field nor the key, and stays open`() {
        show()
        rule.onNodeWithText("New area").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("Hampta")
        keyboard = 320.dp
        rule.onAllNodesWithText("New area").assertCountEquals(0)
        rule.onNode(hasSetTextAction()).assertIsDisplayed().assertIsFocused().performTextInput(" Pass")
        rule.onNodeWithText("Hampta Pass").assertIsDisplayed()
        rule.onNodeWithText("Check the size").assertIsDisplayed()
        keyboard = 0.dp
        rule.onNodeWithText("New area").assertIsDisplayed()
        rule.onNodeWithText("Hampta Pass").assertIsDisplayed()
    }

    /** Otherwise the map would be resized while typing, and something else would be inside the frame. */
    @Test
    fun `typing a name does not move the panel`() {
        show()
        fun places() = listOf("New area", "Check the size").map {
            rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot
        }
        val before = places()
        rule.onNodeWithText("Enter a name first.").assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Hampta")
        rule.onAllNodesWithText("Enter a name first.").assertCountEquals(0)
        assertEquals(before, places())
    }
}
