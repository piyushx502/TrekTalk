package com.trektalk.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.maps.view.components.DeleteChoice
import com.trektalk.maps.view.components.SizeChoice
import com.trektalk.maps.view.components.SizeResult
import com.trektalk.maps.view.components.deleteQuestion
import com.trektalk.maps.view.components.sizeQuestion
import com.trektalk.maps.view.screens.NewAreaScreen
import com.trektalk.maps.view.screens.OfflineMapsScreen
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.SizeCheck
import com.trektalk.shared.presentation.maps.OfflineMapsState
import org.junit.Test

class MapsPictures : Pictures() {
    private val areas = listOf(
        Area(1, "Hampta Pass", AreaState.Downloading, 46, 8_100_000),
        Area(2, "Sandakphu and Singalila National Park", AreaState.WaitingForSignal, 72, 31_000_000),
        Area(3, "Kedarkantha", AreaState.Paused, 12, 2_300_000),
        Area(4, "Valley of Flowers", AreaState.Complete, 100, 17_400_000),
        Area(5, "Ladakh", AreaState.TooLarge, 100, 50_000_000),
    )

    private fun list(name: String, look: Look, areas: List<Area>) = picture(name, look) {
        InApp(look) { OfflineMapsScreen(OfflineMapsState(areas), onAdd = {}, onResume = {}, onDelete = {}) }
    }

    @Composable
    private fun NewArea() =
        NewAreaScreen(OfflineMapsState(), onCheck = {}, onCancelCheck = {}, onDownload = { _, _ -> })

    private fun newArea(look: Look) = picture("new-area", look) { InApp(look) { NewArea() } }

    @Test
    fun listLight() = list("areas", Look.Light, areas)

    @Test
    fun listDark() = list("areas", Look.Dark, areas)

    @Test
    fun listLargeText() = list("areas", Look.LargeText, areas)

    @Test
    fun listSideways() = list("areas", Look.Sideways, areas)

    @Test
    fun emptyLight() = list("areas-empty", Look.Light, emptyList())

    @Test
    fun emptyDark() = list("areas-empty", Look.Dark, emptyList())

    @Test
    fun emptyLargeText() = list("areas-empty", Look.LargeText, emptyList())

    @Test
    fun emptySideways() = list("areas-empty", Look.Sideways, emptyList())

    @Test
    fun newAreaLight() = newArea(Look.Light)

    @Test
    fun newAreaDark() = newArea(Look.Dark)

    @Test
    fun newAreaLargeText() = newArea(Look.LargeText)

    @Test
    fun newAreaSideways() = newArea(Look.Sideways)

    @Test
    fun newAreaOnSmallPhone() = picture("new-area-small", Look.Light) {
        Box(Modifier.size(360.dp, 510.dp)) { NewArea() }
    }

    /** As little height as a small phone has above its keyboard: 250 dp. */
    @Test
    fun newAreaWithKeyboard() = picture("new-area-keyboard", Look.Light) {
        Box(Modifier.width(360.dp)) { NewArea() }
        Keyboard(640.dp)
    }

    @Test
    fun sizeChecks() = picture("size-checks", Look.Light) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(32.dp)) {
            SizeResult(SizeCheck.Checking)
            SizeResult(SizeCheck.Ready(Bounds(0.0, 0.0, 1.0, 1.0), 17_400_000, onMobileData = true))
            SizeResult(SizeCheck.TooLarge)
            SizeResult(SizeCheck.NoStorage)
            SizeResult(SizeCheck.NoConnection)
        }
    }

    /** What stands in a sheet, because a sheet itself is not part of a picture. */
    private fun sheet(name: String, look: Look, title: @Composable () -> String?, content: @Composable () -> Unit) =
        picture(name, look) {
            Box(Modifier.fillMaxSize().background(LocalPageColors.current.ground).padding(top = Space.xl)) {
                SheetContent(title()) { content() }
            }
        }

    private fun sizeSheet(name: String, look: Look, check: SizeCheck) =
        sheet(name, look, { sizeQuestion("Hampta Pass", check) }) { SizeChoice(check, onDownload = {}, onCancel = {}) }

    private fun deleteSheet(look: Look) =
        sheet("delete-area", look, { deleteQuestion(areas[3]) }) { DeleteChoice(onDelete = {}, onKeep = {}) }

    private val ready = SizeCheck.Ready(Bounds(0.0, 0.0, 1.0, 1.0), 17_400_000, onMobileData = true)

    @Test
    fun sizeSheetLight() = sizeSheet("size-sheet", Look.Light, ready)

    @Test
    fun sizeSheetDark() = sizeSheet("size-sheet", Look.Dark, ready)

    @Test
    fun sizeSheetLargeText() = sizeSheet("size-sheet", Look.LargeText, ready)

    @Test
    fun sizeSheetWhileChecking() = sizeSheet("size-sheet-checking", Look.Dark, SizeCheck.Checking)

    @Test
    fun sizeSheetWithProblem() = sizeSheet("size-sheet-problem", Look.Light, SizeCheck.NoConnection)

    @Test
    fun deleteSheetLight() = deleteSheet(Look.Light)

    @Test
    fun deleteSheetDark() = deleteSheet(Look.Dark)

    @Test
    fun deleteSheetLargeText() = deleteSheet(Look.LargeText)
}
