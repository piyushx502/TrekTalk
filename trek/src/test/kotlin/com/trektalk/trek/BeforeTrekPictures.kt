package com.trektalk.trek

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.view.components.ModeChoice
import com.trektalk.trek.view.components.PermissionExplanation
import com.trektalk.trek.view.components.TrekCheckKey
import org.junit.Test

/** What stands on the Trek tab before a trek, and before the first one. */
class BeforeTrekPictures : Pictures() {
    private fun parts(look: Look) = picture("before-parts", look) {
        Column(
            Modifier.fillMaxSize().background(LocalPageColors.current.ground).padding(16.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            TrekCheckKey(2) {}
            ModeChoice(TrackingMode.Endurance, {})
            TrekCheckKey(0) {}
            if (look != Look.LargeText && look != Look.Sideways) ModeChoice(TrackingMode.Performance, {})
        }
    }

    @Test fun partsLight() = parts(Look.Light)

    @Test fun partsDark() = parts(Look.Dark)

    @Test fun partsLarge() = parts(Look.LargeText)

    @Test fun partsSideways() = parts(Look.Sideways)

    private fun page(name: String, look: Look, denied: Boolean, direction: LayoutDirection = LayoutDirection.Ltr) =
        picture(name, look) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                MapInApp(look) { PermissionExplanation({ Sos(it) }, denied, onAllow = {}, onSettings = {}) }
            }
        }

    @Test fun allowLight() = page("allow", Look.Light, denied = false)

    @Test fun allowDark() = page("allow", Look.Dark, denied = false)

    @Test fun allowLarge() = page("allow", Look.LargeText, denied = false)

    @Test fun allowSideways() = page("allow", Look.Sideways, denied = false)

    @Test fun allowRightToLeft() = page("allow-right-to-left", Look.Light, denied = false, LayoutDirection.Rtl)

    @Test fun refusedLight() = page("refused", Look.Light, denied = true)

    @Test fun refusedDark() = page("refused", Look.Dark, denied = true)

    @Test fun refusedLarge() = page("refused", Look.LargeText, denied = true)

    @Test fun refusedSideways() = page("refused", Look.Sideways, denied = true)
}

@Composable
private fun Sos(modifier: Modifier) = Box(
    modifier.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape), Alignment.Center,
) { Text("SOS", color = Color.White) }
