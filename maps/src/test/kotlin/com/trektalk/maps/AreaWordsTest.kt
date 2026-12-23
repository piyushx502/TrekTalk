package com.trektalk.maps

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.maps.view.components.SizeCheckDialog
import com.trektalk.maps.view.screens.OfflineMapsScreen
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.SizeCheck
import com.trektalk.shared.presentation.maps.OfflineMapsState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class AreaWordsTest {
    @get:Rule
    val rule = createComposeRule()

    private val area = Area(1, "Ladakh", AreaState.Downloading, percent = 46, bytes = 17_000_000)
    private var state by mutableStateOf(OfflineMapsState(listOf(area)))
    private var check by mutableStateOf<SizeCheck>(SizeCheck.Checking)
    private val done = mutableListOf<String>()

    private fun showList() = rule.setContent {
        TrekTalkTheme {
            OfflineMapsScreen(state, onAdd = {}, onResume = { done += "resume" }, onDelete = { done += "delete" })
        }
    }

    /** A screen reader reads the name and all of the [words] together. */
    private fun expect(look: AreaState, vararg words: String) {
        state = OfflineMapsState(listOf(area.copy(state = look)))
        rule.onNode(words.fold(hasText("Ladakh")) { all, word -> all and hasText(word, substring = true) })
            .assertIsDisplayed()
    }

    @Test
    fun `every state of an area is said in words`() {
        showList()
        expect(AreaState.Downloading, "Downloading", "46%", "17 MB")
        expect(AreaState.WaitingForSignal, "Waiting for signal", "46%")
        expect(AreaState.Paused, "Paused", "46%")
        expect(AreaState.Complete, "Ready", "17 MB")
        expect(AreaState.TooLarge, "over the limit of 50 MB")
        assertEquals(5, AreaState.entries.size)
    }

    @Test
    fun `a paused download is resumed, and nothing is deleted without a question`() {
        state = OfflineMapsState(listOf(area.copy(state = AreaState.Paused)))
        showList()
        rule.onNodeWithContentDescription("Resume Ladakh").performClick()
        rule.onNodeWithContentDescription("Delete Ladakh").performClick()
        assertEquals(listOf("resume"), done)
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf("resume", "delete"), done)
    }

    @Test
    fun `the download key waits for the size`() {
        val bounds = Bounds(30.0, 79.0, 31.0, 80.0)
        val downloaded = mutableListOf<Bounds>()
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TrekTalkTheme { SizeCheckDialog("Ladakh", check, onDownload = { downloaded += it }, onCancel = {}) }
            }
        }
        rule.onNodeWithText("Download").assertIsNotEnabled()
        check = SizeCheck.Ready(bounds, 17_000_000, onMobileData = true)
        rule.onNode(hasContentDescription("About 17 MB. You are on mobile data", substring = true)).assertIsDisplayed()
        rule.onNodeWithText("Download").assertIsEnabled().performClick()
        assertEquals(listOf(bounds), downloaded)
        check = SizeCheck.NoConnection
        rule.onNodeWithContentDescription("No connection", substring = true).assertIsDisplayed()
        rule.onNodeWithText("OK").assertIsEnabled()
    }
}
