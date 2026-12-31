package com.trektalk.app.view

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import com.trektalk.app.view.components.*
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.squad.view.components.talk.TalkKey
import com.trektalk.squad.view.components.talk.TalkLook
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** A message over a page with a map. A plain light area stands in for the map. */
class MapPagePictures : Pictures() {
    private fun page(look: Look, isDark: Boolean = false, name: String = "map-page", isRtl: Boolean = false) =
        picture(name, look) {
            val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) { Page(look, isDark) }
        }

    @Composable
    private fun Page(look: Look, isDark: Boolean) {
        val activity = LocalActivity.current
        val clock = with(LocalDensity.current) { 24.dp.roundToPx() }
        val talk = TalkKey(TalkLook.Ready, "", null, {}, {}, {})
        val messages = remember { SnackbarHostState() }
        var sos by remember { mutableStateOf<IntRect?>(null) }
        LaunchedEffect(Unit) {
            activity?.showClock(clock)
            val text = "Hold for 5 seconds to send an SOS to all squads"
            messages.showSnackbar(text, duration = SnackbarDuration.Indefinite)
        }
        TrekTalkTheme(isDark) {
            AppFrame(
                messages, sosBars = {},
                tabs = { TalkTabs(BottomNavOptions.Trek, isSomeoneWaiting = false, talk, {}, it) },
                messageEdges = { edgesAroundSos(sos, it) }, isMapOnTop = true,
            ) {
                Box(Modifier.behindClock(), propagateMinConstraints = true) {
                    MapAndSheet(
                        map = { Box(Modifier.background(Color(0xFFE4EBDD))) },
                        sheet = { Box(Modifier.height(150.dp)) },
                        actions = { PillButton("Start trek", {}, Modifier.fillMaxWidth()) },
                        sosButton = { button ->
                            val isLarge = look.fontScale > 1f
                            val size = if (isLarge) button.size(124.dp, 64.dp) else button.size(104.dp, 56.dp)
                            Box(
                                size.background(SosRed, CircleShape).onGloballyPositioned {
                                    sos = IntRect(it.positionInWindow().round(), it.size)
                                },
                            )
                        },
                        start = {
                            val card = Modifier.background(LocalPageColors.current.card, CircleShape)
                            Text("Sahyadri group", card.padding(16.dp), maxLines = 1)
                        },
                        sign = { PillSign(DesignR.drawable.ic_my_location, "Show my location", {}) },
                    )
                }
            }
        }
    }

    @Test fun light() = page(Look.Light)

    @Test fun dark() = page(Look.Dark, isDark = true)

    @Test fun largeText() = page(Look.LargeText)

    @Test fun sideways() = page(Look.Sideways)

    @Test fun sidewaysRtl() = page(Look.Sideways, name = "map-page-rtl", isRtl = true)

    @Test fun sidewaysDark() = page(Look.Sideways, isDark = true, name = "map-page-dark")

    /** The window of a tablet, which is none of the usual ways to look at a screen. */
    private fun tablet(isDark: Boolean) {
        RuntimeEnvironment.setQualifiers("w800dp-h1256dp-notnight-mdpi")
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { Page(Look.Light, isDark) }
        }
        rule.waitForIdle()
        save(if (isDark) "map-page-tablet-dark" else "map-page-tablet", Look.Light)
    }

    @Test fun tablet() = tablet(isDark = false)

    @Test fun tabletDark() = tablet(isDark = true)
}
