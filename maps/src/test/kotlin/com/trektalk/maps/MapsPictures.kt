package com.trektalk.maps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.maps.view.components.SizeResult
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
    fun empty() = list("areas-empty", Look.Light, emptyList())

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
}
