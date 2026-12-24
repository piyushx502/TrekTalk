package com.trektalk.app.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.BarSpace
import com.trektalk.app.view.components.TALK_SIZE
import com.trektalk.app.view.components.TALK_TOP
import com.trektalk.app.view.components.TabGlide
import com.trektalk.app.view.components.TabPlaces
import com.trektalk.app.view.components.TalkTabs
import com.trektalk.app.view.components.rememberBarLook
import com.trektalk.app.view.components.rememberTabNames
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.squad.R as SquadR
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook
import com.trektalk.trek.view.screens.TrekScreen
import org.junit.Test

class BarPictures : Pictures() {
    @Composable
    private fun App(
        open: BottomNavOptions, talk: TalkLook, isSomeoneWaiting: Boolean = true,
        messages: SnackbarHostState = remember { SnackbarHostState() },
    ) = AppFrame(
        messages, sosBars = {},
        tabs = { TalkTabs(open, isSomeoneWaiting, TalkKey(talk, "", null, {}, {}, {}), {}, it) },
    ) {
        TrekScreen(
            TrekState(whereabouts = Whereabouts(0)), isAllowed = true, isDenied = false,
            sosButton = { Box(it.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape)) },
            checkButton = {},
            onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _ -> }, onFinish = {},
            onFinishInterrupted = {}, onCompany = {}, hasContact = true, onContact = {},
        )
    }

    private fun app(
        name: String, look: Look, open: BottomNavOptions = BottomNavOptions.Trek, talk: TalkLook = TalkLook.Ready,
    ) = picture("app-$name", look) { App(open, talk) }

    @Test fun light() = app("tabs", Look.Light)

    @Test fun dark() = app("tabs", Look.Dark, BottomNavOptions.History)

    @Test fun large() = app("tabs", Look.LargeText, BottomNavOptions.History)

    @Test fun sideways() = app("tabs", Look.Sideways, BottomNavOptions.Squad)

    @Test fun talking() = app("talking", Look.Light, talk = TalkLook.Talking(9))

    @Test fun talkingDark() = app("talking", Look.Dark, talk = TalkLook.Talking(9))

    @Test fun talkingLarge() = app("talking", Look.LargeText, talk = TalkLook.Talking(15))

    @Test fun talkingSideways() = app("talking", Look.Sideways, talk = TalkLook.Talking(9))

    @Test fun busy() = app("busy", Look.Light, talk = TalkLook.Busy)

    @Test fun busyDark() = app("busy", Look.Dark, talk = TalkLook.Busy)

    @Test fun join() = app("join", Look.Light, talk = TalkLook.Join)

    /** A tap on Talk without a trek. */
    private fun message(look: Look) = picture("app-message", look) {
        val messages = remember { SnackbarHostState() }
        val text = stringResource(SquadR.string.squad_talk_needs_trek)
        LaunchedEffect(Unit) { messages.showSnackbar(text, duration = SnackbarDuration.Indefinite) }
        App(BottomNavOptions.Trek, TalkLook.Busy, messages = messages)
    }

    @Test fun message() = message(Look.Light)

    @Test fun messageDark() = message(Look.Dark)

    @Test fun messageLarge() = message(Look.LargeText)

    @Test fun messageSideways() = message(Look.Sideways)

    @Test fun rightToLeft() = picture("app-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            App(BottomNavOptions.Profile, TalkLook.Ready)
        }
    }

    /** The movement past Talk, picture by picture. */
    @Composable
    private fun Film(isUpright: Boolean, from: Int, to: Int, times: List<Float>) {
        val unit = if (isUpright) BarSpace.Upright else BarSpace.Lying
        val names = rememberTabNames(unit, isUpright, Float.MAX_VALUE)
        val length = if (isUpright) TabPlaces.lengthFor(names.mostRoom(), names.end, 44f) else 358f
        val places = TabPlaces(length, names.rooms, names.end, if (isUpright) 44f else 48f)
        val space = BarSpace(length, isUpright, isRtl = false, unit)
        val look = rememberBarLook(space, names, isSomeoneWaiting = true)
        val glide = TabGlide.at(places, from).turnTo(to, 0f)
        val frames = @Composable {
            for (time in times) {
                Box(
                    Modifier.size(space.width, space.height).drawBehind {
                        look.run {
                            drawBar()
                            drawTabs(glide.frame(time), alpha = 1f)
                        }
                    },
                    AbsoluteAlignment.TopLeft,
                ) {
                    space.run {
                        val talk = Modifier.part(-TALK_SIZE / 2, TALK_SIZE, TALK_TOP, TALK_SIZE)
                        Box(talk.drawBehind { look.run { drawTalk(TalkLook.Ready, isHeld = false) } })
                    }
                }
                Box(Modifier.size(4.dp))
            }
        }
        Box(Modifier.fillMaxSize().background(LocalDeckColors.current.ground), Alignment.TopCenter) {
            if (isUpright) Row { frames() } else Column { frames() }
        }
    }

    @Test fun filmThere() = picture("film-there", Look.Light) {
        Film(isUpright = false, 1, 2, listOf(0f, 120f, 200f, 260f, 320f, 380f, 440f, 520f, 700f))
    }

    @Test fun filmBack() = picture("film-back", Look.Dark) {
        Film(isUpright = false, 3, 0, listOf(0f, 160f, 240f, 300f, 360f, 420f, 500f, 600f, 700f))
    }

    @Test fun filmUpright() = picture("film-upright", Look.Sideways) {
        Film(isUpright = true, 1, 2, listOf(0f, 160f, 240f, 320f, 400f, 480f, 700f))
    }
}
