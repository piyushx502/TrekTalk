package com.trektalk.sos

import android.app.Application
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.sos.view.components.EmergencyContactRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The sheet that changes the emergency contact. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class EmergencyContactTest {
    @get:Rule
    val rule = createComposeRule()

    private var number by mutableStateOf("+91 98765 43210")
    private var textsItself by mutableStateOf(true)
    private val saved = mutableListOf<String>()
    private val field get() = rule.onNode(hasSetTextAction())

    private fun restartable() = StateRestorationTester(rule).apply {
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TrekTalkTheme {
                    Column {
                        EmergencyContactRow(
                            number,
                            onSave = {
                                saved += it
                                number = it
                            },
                            textsItself = textsItself, sosButton = { Text("SOS", it) },
                        )
                    }
                }
            }
        }
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun open() {
        rule.onNodeWithText("Emergency contact").performClick()
        rule.waitForIdle()
    }

    @Test
    fun `only a number can be saved, and an empty one removes it`() {
        restartable()
        open()
        rule.onNodeWithText("SOS").assertExists("the button stays above the sheet")
        field.performTextReplacement("+91 (22) 12x34" + "5".repeat(40))
        tap("Save number")
        assertEquals("+91 (22) 1234" + "5".repeat(17), saved.single())
        open()
        field.performTextReplacement("+ ()")
        rule.onNodeWithText("Save number").assertIsNotEnabled()
        field.performTextReplacement("")
        rule.onNodeWithText("Save number").assertIsEnabled()
        tap("Save number")
        assertEquals("", saved.last())
        rule.onNodeWithText("Add a phone number").assertExists()
    }

    @Test
    fun `cancel changes nothing`() {
        restartable()
        open()
        field.performTextReplacement("123")
        tap("Cancel")
        assertTrue(saved.isEmpty())
        rule.onNodeWithText("Save number").assertDoesNotExist()
    }

    @Test
    fun `the sheet says what the app will do`() {
        restartable()
        open()
        val itself = "During an SOS, TrekTalk texts this person your position by itself. " +
            "Your phone company may charge for it."
        rule.onNodeWithText(itself).assertExists()
        textsItself = false
        rule.onNodeWithText(itself).assertDoesNotExist()
        rule.onNodeWithText("During an SOS, you can text this person your position with one tap.").assertExists()
    }

    @Test
    fun `what was typed survives a turn of the phone`() {
        val screen = restartable()
        open()
        field.performTextReplacement("98000 1")
        screen.emulateSavedInstanceStateRestore()
        field.assertTextContains("98000 1")
        tap("Save number")
        assertEquals(listOf("98000 1"), saved)
    }

    @Test
    fun `the keyboard covers nothing`() = checkAboveKeyboard(300)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the keyboard covers nothing sideways`() = checkAboveKeyboard(200)

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun `the keyboard covers nothing with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        checkAboveKeyboard(300)
    }

    /** Everything can be scrolled to a place above the keyboard. */
    private fun checkAboveKeyboard(keyboard: Int) {
        restartable()
        open()
        val window = checkNotNull(ShadowDialog.getLatestDialog().window).decorView
        val density = window.resources.displayMetrics.density
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (keyboard * density).toInt()))
            .setVisible(WindowInsetsCompat.Type.ime(), true).build()
        rule.runOnUiThread { tell(window, insets) }
        rule.waitForIdle()
        val top = (window.height / density).dp - keyboard.dp
        for (part in listOf(field, rule.onNodeWithText("Save number"), rule.onNodeWithText("Cancel"))) {
            part.performScrollTo()
            rule.waitForIdle()
            val place = part.getUnclippedBoundsInRoot()
            assertTrue("$place is not above $top", place.bottom <= top && place.top >= 0.dp)
        }
    }

    private fun tell(view: View, insets: WindowInsetsCompat) {
        insets.toWindowInsets()?.let(view::dispatchApplyWindowInsets)
        if (view is ViewGroup) for (i in 0 until view.childCount) tell(view.getChildAt(i), insets)
    }
}
