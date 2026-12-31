package com.trektalk.app.view

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import com.trektalk.app.view.components.*
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.theme.*
import com.trektalk.shared.data.push.PushState
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.squad.R as SquadR
import com.trektalk.squad.view.components.talk.TalkKey
import com.trektalk.squad.view.components.talk.TalkLook
import com.trektalk.trek.view.components.*
import com.trektalk.trek.view.screens.TrekScreen
import kotlin.math.sin
import org.junit.Test

class BarPictures : Pictures() {
    @Composable
    private fun App(
        open: BottomNavOptions, talk: TalkLook, isSomeoneWaiting: Boolean = true,
        messages: SnackbarHostState = remember { SnackbarHostState() },
        state: TrekState = TrekState(whereabouts = Whereabouts(0)), isAllowed: Boolean = true,
    ) {
        val activity = LocalActivity.current
        val clock = with(LocalDensity.current) { 24.dp.roundToPx() }
        LaunchedEffect(Unit) { activity?.showClock(clock) }
        var sos by remember { mutableStateOf<IntRect?>(null) }
        AppFrame(
            messages, sosBars = {},
            tabs = { TalkTabs(open, isSomeoneWaiting, TalkKey(talk, "", null, {}, {}, {}), {}, it) },
            messageEdges = { edgesAroundSos(sos, it) }, isMapOnTop = isAllowed,
        ) {
            Box(Modifier.behindClock(), propagateMinConstraints = true) {
                TrekScreen(
                    state, TrekUser(isAllowed, isDenied = false, hasContact = true), NoTrekActions,
                    sosButton = { button ->
                        Box(
                            button.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape)
                                .onGloballyPositioned { sos = IntRect(it.positionInWindow().round(), it.size) },
                        )
                    },
                    checkButton = { TrekCheckButton(PushState.NotAsked) {} },
                )
            }
        }
    }

    private fun page(name: String, look: Look, state: TrekState, isAllowed: Boolean = true) =
        picture("app-$name", look) { App(BottomNavOptions.Trek, TalkLook.Ready, state = state, isAllowed = isAllowed) }

    private val recording = TrekState(
        TrekView(
            Trek(1, System.currentTimeMillis() - 10_030_000, null, TrackingMode.Endurance),
            List(400) {
                val height = 3_000 + 80 * sin(it / 40.0) + it
                TrackPoint(it + 1L, 1, it * 12_000L, 32 + it * 0.0002, 77.0, 5f, height, null, null)
            },
            TrackStats(8_440.0, 665.0),
        ),
        whereabouts = Whereabouts(0), isRecording = true,
    )

    @Test fun recording() = page("recording", Look.Light, recording)

    @Test fun recordingDark() = page("recording", Look.Dark, recording)

    @Test fun recordingLarge() = page("recording", Look.LargeText, recording)

    @Test fun recordingSideways() = page("recording", Look.Sideways, recording)

    @Test fun permission() = page("permission", Look.Light, TrekState(whereabouts = Whereabouts(0)), isAllowed = false)

    @Test fun permissionDark() =
        page("permission", Look.Dark, TrekState(whereabouts = Whereabouts(0)), isAllowed = false)

    @Test fun permissionSideways() =
        page("permission", Look.Sideways, TrekState(whereabouts = Whereabouts(0)), isAllowed = false)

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
