package com.trektalk.trek

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MapColors
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.view.components.CompanyKey
import com.trektalk.trek.view.components.FinishButton
import com.trektalk.trek.view.components.InterruptedText
import com.trektalk.trek.view.components.MarkerCard
import com.trektalk.trek.view.components.RecordingFigures
import com.trektalk.trek.view.components.RecordingStatus
import com.trektalk.trek.view.components.RecordingTiles
import org.junit.Test

/** The parts of a running trek without the screen around them. */
class RecordingPictures : Pictures() {
    @Test fun recordingLight() = sheet("part-recording", Look.Light) { Recording() }

    @Test fun recordingDark() = sheet("part-recording", Look.Dark) { Recording() }

    @Test fun recordingLarge() = sheet("part-recording", Look.LargeText) { Recording() }

    @Test fun recordingSideways() = sheet("part-recording", Look.Sideways) { Recording() }

    @Test fun recordingRightToLeft() = sheet("part-recording-right-to-left", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Recording(isUnreachable = true) }
        }
    }

    @Test fun statusLight() = sheet("part-status", Look.Light) { Statuses() }

    @Test fun statusDark() = sheet("part-status", Look.Dark) { Statuses() }

    @Test fun statusLarge() = sheet("part-status", Look.LargeText) { Statuses() }

    @Test fun startLight() = sheet("part-start", Look.Light) {
        RecordingStatus(TrackingMode.Endurance, isGpsOn = true, hasPosition = false, isSquadUnreachable = false)
        RecordingFigures(0.0, { 12_000 })
        RecordingTiles(0.0, 0.0, { 12_000 })
    }

    @Test fun finishLight() = sheet("part-finish", Look.Light) { Endings() }

    @Test fun finishDark() = sheet("part-finish", Look.Dark) { Endings() }

    @Test fun finishLarge() = sheet("part-finish", Look.LargeText) { Endings() }

    @Test fun onMapLight() = onMap(Look.Light)

    @Test fun onMapDark() = onMap(Look.Dark)

    @Test fun onMapLarge() = onMap(Look.LargeText)

    private fun sheet(name: String, look: Look, content: @Composable ColumnScope.() -> Unit) = picture(name, look) {
        val sheet = if (look == Look.Sideways) Modifier.width(338.dp) else Modifier
        Column(
            sheet.fillMaxSize().background(LocalPageColors.current.ground).padding(16.dp),
            Arrangement.spacedBy(10.dp), content = content,
        )
    }

    private fun onMap(look: Look) = picture("part-on-map", look) {
        Column(Modifier.fillMaxSize().background(MapColors.PaleTrail).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            val key = Modifier.widthIn(max = 222.dp)
            CompanyKey(company(TrekCompany.OneSquad("1")), true, {}, key)
            CompanyKey(company(TrekCompany.OneSquad("3")), false, {}, key)
            CompanyKey(company(TrekCompany.OnlyMe), true, {}, key)
            val phone = Whereabouts(340, TrackPoint(1, 1, 0, 32.2, 77.3, 5f, null, null, null))
            MarkerCard(
                Marker(1, "Meera", 32.2058, 77.3, null, 64, 330, MarkerLook.Fresh), phone, {}, Modifier.width(242.dp),
            )
            MarkerCard(
                Marker(1, "Meera Balasubramanian", 32.31, 77.3, null, 14, 0, MarkerLook.Fading), phone, {},
                Modifier.width(242.dp),
            )
        }
    }
}

@Composable
private fun Recording(isUnreachable: Boolean = false) {
    RecordingStatus(TrackingMode.Endurance, isGpsOn = true, hasPosition = true, isUnreachable)
    RecordingFigures(8_440.0, { 10_030_000 })
    RecordingTiles(8_440.0, 665.0, { 10_030_000 })
    FinishButton({}, isSosActive = false)
}

@Composable
private fun Statuses() {
    val mode = TrackingMode.Performance
    RecordingStatus(mode, isGpsOn = true, hasPosition = true, isSquadUnreachable = false)
    RecordingStatus(mode, isGpsOn = true, hasPosition = true, isSquadUnreachable = true)
    RecordingStatus(mode, isGpsOn = true, hasPosition = false, isSquadUnreachable = true)
    RecordingStatus(mode, isGpsOn = false, hasPosition = true, isSquadUnreachable = true)
}

@Composable
private fun Endings() {
    FinishButton({}, isSosActive = false)
    FinishButton({}, isSosActive = true)
    InterruptedText()
    PillButton("Continue", {})
    FinishButton({}, isSosActive = false, keepsRoom = false)
}
