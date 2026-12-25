package com.trektalk.trek

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.trek.view.components.PermissionExplanation
import org.junit.Test

/** The page after the location was refused, from its top and at its end. */
class LocationRefusedPictures : Pictures() {
    private fun page(look: Look, name: String = "location-refused", direction: LayoutDirection = LayoutDirection.Ltr) {
        picture(name, look) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                InApp(look) {
                    PermissionExplanation({ Sos(look, it) }, denied = true, onAllow = {}, onSettings = {})
                }
            }
        }
        rule.onNodeWithText("Why TrekTalk needs it").performScrollTo()
        rule.waitForIdle()
        save("$name-steps", look)
    }

    @Test fun light() = page(Look.Light)

    @Test fun dark() = page(Look.Dark)

    @Test fun large() = page(Look.LargeText)

    @Test fun sideways() = page(Look.Sideways)

    @Test fun rightToLeft() = page(Look.Light, "location-refused-right-to-left", LayoutDirection.Rtl)

    @Test fun rightToLeftLarge() = page(Look.LargeText, "location-refused-right-to-left", LayoutDirection.Rtl)
}

/** As large as the real one, which grows with large text. */
@Composable
private fun Sos(look: Look, modifier: Modifier) {
    val size = if (look == Look.LargeText) DpSize(124.dp, 64.dp) else DpSize(TouchSize.sos, TouchSize.sosHeight)
    Box(modifier.size(size).background(SosRed, CircleShape), Alignment.Center) { Text("SOS", color = Color.White) }
}
