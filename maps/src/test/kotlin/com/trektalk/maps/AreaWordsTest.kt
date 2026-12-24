package com.trektalk.maps

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.maps.view.components.SizeCheckSheet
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

    @Composable
    private fun AreaList() = TrekTalkTheme {
        OfflineMapsScreen(
            state, onAdd = { done += "add" }, onResume = { done += "resume" }, onDelete = { done += "delete" },
        )
    }

    private fun showList() = rule.setContent { AreaList() }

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
    fun `an area that is too large shows no figures`() {
        state = OfflineMapsState(listOf(area.copy(state = AreaState.TooLarge)))
        showList()
        rule.onAllNodes(hasText("Ladakh") and hasText("46%", substring = true)).assertCountEquals(0)
        rule.onAllNodes(hasText("Ladakh") and hasText("17 MB", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `the first line says how many areas there are and how much room they take`() {
        showList()
        rule.onNodeWithText("On this phone").assertIsDisplayed()
        rule.onNodeWithText("1 area, 17 MB").assertIsDisplayed()
        state = OfflineMapsState(
            listOf(area, area.copy(id = 2, bytes = 31_000_000), area.copy(id = 3, bytes = 16_000_000)),
        )
        rule.onNodeWithText("3 areas, 64 MB").assertIsDisplayed()
    }

    @Test
    fun `a paused download is resumed, and nothing is deleted without a question`() {
        state = OfflineMapsState(listOf(area.copy(state = AreaState.Paused)))
        showList()
        rule.onNodeWithContentDescription("Resume Ladakh").performClick()
        rule.onNodeWithContentDescription("Delete Ladakh").performClick()
        assertEquals(listOf("resume"), done)
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertEquals(listOf("resume", "delete"), done)
    }

    @Test
    fun `only a paused download can be resumed`() {
        showList()
        (AreaState.entries - AreaState.Paused).forEach {
            state = OfflineMapsState(listOf(area.copy(state = it)))
            rule.onAllNodes(hasContentDescription("Resume Ladakh")).assertCountEquals(0)
        }
    }

    @Test
    fun `a download that is kept goes on`() {
        showList()
        rule.onNodeWithContentDescription("Stop downloading Ladakh").performClick()
        rule.onNodeWithText("Stop downloading Ladakh?").assertIsDisplayed()
        rule.onNodeWithText("The map will not work there without signal.").assertIsDisplayed()
        rule.onNodeWithText("Keep").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Stop downloading Ladakh?").assertCountEquals(0)
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `the question is still there after the phone was turned`() {
        state = OfflineMapsState(listOf(area.copy(state = AreaState.Complete)))
        val phone = StateRestorationTester(rule)
        phone.setContent { AreaList() }
        rule.onNodeWithContentDescription("Delete Ladakh").performClick()
        rule.onNodeWithText("Delete Ladakh?").assertIsDisplayed()
        phone.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Delete Ladakh?").assertIsDisplayed()
    }

    @Test
    fun `without areas the page says what to do and where the map is from`() {
        state = OfflineMapsState(emptyList())
        showList()
        rule.onNodeWithText("No areas yet").assertIsDisplayed()
        rule.onNodeWithText("good connection", substring = true).assertIsDisplayed()
        rule.onNodeWithText("OpenStreetMap", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Add an area").performClick()
        assertEquals(listOf("add"), done)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land")
    fun `on its side everything can still be reached`() {
        showList()
        val list = rule.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Add an area"))
        rule.onNodeWithText("Add an area").performClick()
        assertEquals(listOf("add"), done)
        list.performScrollToNode(hasText("Ladakh"))
        rule.onNodeWithText("Ladakh").assertIsDisplayed()
        list.performScrollToNode(hasText("OpenStreetMap", substring = true))
        rule.onNodeWithText("OpenStreetMap", substring = true).assertIsDisplayed()
    }

    @Test
    fun `the download key waits for the size`() {
        val bounds = Bounds(30.0, 79.0, 31.0, 80.0)
        val downloaded = mutableListOf<Bounds>()
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TrekTalkTheme { SizeCheckSheet("Ladakh", check, onDownload = { downloaded += it }, onCancel = {}) }
            }
        }
        rule.onNodeWithText("Download").assertIsNotEnabled()
        check = SizeCheck.NoConnection
        rule.onNodeWithContentDescription("No connection", substring = true).assertIsDisplayed()
        rule.onNodeWithText("OK").assertIsEnabled()
        rule.onAllNodesWithText("Download").assertCountEquals(0)
        check = SizeCheck.Ready(bounds, 17_000_000, onMobileData = true)
        rule.onNode(hasContentDescription("About 17 MB. You are on mobile data", substring = true)).assertIsDisplayed()
        rule.onNodeWithText("Download").assertIsEnabled().performClick()
        rule.waitForIdle()
        assertEquals(listOf(bounds), downloaded)
    }

    @Test
    fun `closing the size check cancels it and downloads nothing`() {
        check = SizeCheck.Ready(Bounds(30.0, 79.0, 31.0, 80.0), 17_000_000, onMobileData = false)
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TrekTalkTheme {
                    SizeCheckSheet(
                        "Ladakh", check, onDownload = { done += "download" }, onCancel = { done += "cancel" },
                    )
                }
            }
        }
        rule.onNodeWithText("Cancel").performClick()
        rule.waitForIdle()
        assertEquals(listOf("cancel"), done)
    }
}
