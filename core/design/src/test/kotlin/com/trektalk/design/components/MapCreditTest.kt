package com.trektalk.design.components

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.trektalk.design.theme.TrekTalkTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MapCreditTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `the source of the map is named for at least five seconds, and then goes`() {
        var isReady by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent { TrekTalkTheme { MapCredit(isReady) } }
        rule.mainClock.advanceTimeBy(10_000)
        val credit = rule.onNodeWithText("OpenStreetMap", substring = true)
        credit.assertDoesNotExist()
        rule.runOnUiThread { isReady = true }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)
        credit.assertExists()
        rule.mainClock.advanceTimeBy(5_000)
        credit.assertExists()
        rule.mainClock.advanceTimeBy(2_500)
        credit.assertDoesNotExist()
    }
}
