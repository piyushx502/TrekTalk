package com.trektalk.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.trektalk.design.components.BatteryLevel
import com.trektalk.design.components.ClimbChart
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.MapAndPanel
import com.trektalk.design.components.Notice
import com.trektalk.design.components.QuietButton
import com.trektalk.design.components.RulerBar
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.StateLine
import com.trektalk.design.components.StateLook
import com.trektalk.design.components.TrekFigures
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import kotlin.math.sin
import org.junit.Test

class PartsPictures : Pictures() {
    @Test
    fun light() = picture("parts", Look.Light) { Parts() }

    @Test
    fun dark() = picture("parts", Look.Dark) { Parts() }

    @Test
    fun largeText() = picture("parts", Look.LargeText) { Parts() }

    @Test
    fun sideways() = picture("parts", Look.Sideways) { Parts() }
}

@Composable
private fun Parts() = MapAndPanel(
    map = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceDim)) },
    readout = {
        StateLine("Recording", StateLook.Good)
        TrekFigures(8_420.0, 612.0, { 10_030_000L })
    },
    corner = { Box(Modifier.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape)) },
    panel = {
        val deck = LocalDeckColors.current
        ClimbChart(List(120) { HeightPoint(it * 70.0, 3000 + it * 4 + 60 * sin(it / 9.0)) }, "Climb", chosen = 70)
        RulerBar({ 0.6f }, 15, 5, deck.live, deck.content)
        Notice("Location is off. Turn it on to continue recording.", isProblem = true)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            BatteryLevel(71)
            BatteryLevel(14)
            QuietButton("Leave squad", {})
        }
    },
    actions = {
        MainButton("Start trek", {}, shape = KeyShape.Go)
        SecondButton("Finish trek", {}, shape = KeyShape.Stop)
        SecondButton("Not now", {}, enabled = false)
    },
)
