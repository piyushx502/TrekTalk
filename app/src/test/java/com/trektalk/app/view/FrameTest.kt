package com.trektalk.app.view

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.HiddenTabs
import com.trektalk.design.theme.TrekTalkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class Window(override val containerDpSize: DpSize) : WindowInfo {
    override val isWindowFocused = true
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FrameTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `a window that gets wider moves the tabs and keeps the screen`() {
        var window by mutableStateOf(Window(DpSize(400.dp, 800.dp)))
        var screens = 0
        rule.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                TrekTalkTheme {
                    AppFrame(
                        remember { SnackbarHostState() }, sosBars = {},
                        tabs = { areBeside -> Text(if (areBeside) "beside" else "below") },
                    ) { LaunchedEffect(Unit) { screens++ } }
                }
            }
        }
        rule.onNodeWithText("below").assertExists()
        window = Window(DpSize(800.dp, 400.dp))
        rule.onNodeWithText("beside").assertExists()
        rule.onNodeWithText("below").assertDoesNotExist()
        assertEquals(1, screens)
    }

    @Test
    fun `hidden tabs take no touches, and their room stays`() {
        var isHidden by mutableStateOf(false)
        var taps = 0
        rule.setContent {
            Box(Modifier.testTag("room")) {
                HiddenTabs(isHidden) { Box(Modifier.size(200.dp, 80.dp).clickable { taps++ }) { Text("Tabs") } }
            }
        }
        rule.onNodeWithText("Tabs").performClick()
        isHidden = true
        rule.waitForIdle()
        rule.onNodeWithText("Tabs").assertDoesNotExist()
        rule.onNodeWithTag("room").assertHeightIsEqualTo(80.dp)
        rule.onNodeWithTag("room").performTouchInput { click() }
        assertEquals(1, taps)
        isHidden = false
        rule.onNodeWithText("Tabs").performClick()
        assertEquals(2, taps)
    }

    @Test
    fun `a message does not take touches from what is below it`() {
        val messages = SnackbarHostState()
        var taps = 0
        rule.setContent {
            LaunchedEffect(Unit) { messages.showSnackbar("Hold longer", duration = SnackbarDuration.Indefinite) }
            TrekTalkTheme {
                AppFrame(messages, sosBars = {}, tabs = {}) { Box(Modifier.fillMaxSize().clickable { taps++ }) }
            }
        }
        rule.onNodeWithText("Hold longer").performTouchInput { click() }
        assertEquals(1, taps)
    }
}
