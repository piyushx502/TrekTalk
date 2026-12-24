package com.trektalk.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import org.junit.Test

/** The message lies over the lower edge of a sheet. */
class SheetMessagePictures : Pictures() {
    private fun message(look: Look) = picture("sheet-message", look) {
        Box(Modifier.background(LocalPageColors.current.ground).padding(top = 31.dp)) {
            SheetWithMessages {
                val message = LocalSheetMessage.current
                LaunchedEffect(Unit) { message?.invoke("Hold the button for 3 seconds to send an SOS.") }
                SheetContent("Leave Family?") {
                    Text("To come back, you need an invite and must be accepted again.")
                    PillButton("Leave squad", {}, Modifier.padding(top = Space.l).fillMaxWidth())
                    PillButton("Cancel", {}, Modifier.padding(top = Space.s).fillMaxWidth(), isQuiet = true)
                }
            }
        }
    }

    @Test
    fun light() = message(Look.Light)

    @Test
    fun dark() = message(Look.Dark)

    @Test
    fun largeText() = message(Look.LargeText)

    @Test
    fun sideways() = message(Look.Sideways)
}
