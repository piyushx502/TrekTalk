package com.trektalk.trek

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.MapAndPanel
import com.trektalk.design.components.MapButton
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.push.PushState
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.trackStats
import com.trektalk.shared.presentation.push.TestAlarm
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.components.CompanyContent
import com.trektalk.trek.view.components.CompanyQuestion
import com.trektalk.trek.view.components.ContactContent
import com.trektalk.trek.view.components.FinishContent
import com.trektalk.trek.view.components.LocationOffContent
import com.trektalk.trek.view.components.MarkerCard
import com.trektalk.trek.view.components.OnTheMap
import com.trektalk.trek.view.components.PermissionExplanation
import com.trektalk.trek.view.components.TrekCheckKey
import com.trektalk.trek.view.components.pushCheck
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckScreen
import com.trektalk.trek.view.screens.TrekScreen
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import org.junit.Test

class TrekPictures : Pictures() {
    private val nothing = TrekState(whereabouts = Whereabouts(0))
    private val together = company(chosen = TrekCompany.OneSquad("1"))
    private val recording = nothing.copy(current = trek(walk()), isRecording = true, company = together)
    private val justStarted = nothing.copy(current = trek(emptyList(), minutes = 0), isRecording = true)

    private fun trek(points: List<TrackPoint>, minutes: Int = 167, mode: TrackingMode = TrackingMode.Endurance) =
        TrekView(
            Trek(1, System.currentTimeMillis() - minutes * 60_000L - 10_000, null, mode), points,
            if (points.isEmpty()) TrackStats(0.0, 0.0) else trackStats(points),
        )

    /** Up a valley, over a shoulder, and on to a pass. */
    private fun walk() = List(800) { i ->
        val height = 3_020 + i * 0.72 + 55 * sin(i / 60.0) + 14 * sin(i / 17.0)
        TrackPoint(i.toLong(), 1, i * 12_000L, 32.20 + i * 0.000095, 77.30, 6f, height, null, null)
    }

    private fun screen(name: String, state: TrekState, look: Look, open: Int = 2, isAllowed: Boolean = true) =
        picture(name, look) { InApp(look) { Trek(state, open, isAllowed) } }

    @Test fun beforeLight() = screen("before", nothing, Look.Light)

    @Test fun beforeDark() = screen("before", nothing, Look.Dark)

    @Test fun beforeLarge() = screen("before", nothing, Look.LargeText)

    @Test fun beforeSideways() = screen("before", nothing, Look.Sideways)

    @Test fun beforeAllReady() = screen("before-ready", nothing, Look.Light, open = 0)

    @Test fun recordingLight() = screen("recording", recording, Look.Light)

    @Test fun recordingDark() = screen("recording", recording, Look.Dark)

    @Test fun recordingLarge() = screen("recording", recording, Look.LargeText)

    @Test fun recordingSideways() = screen("recording", recording, Look.Sideways)

    @Test fun waiting() = screen("waiting", justStarted, Look.Light)

    @Test fun waitingLarge() = screen("waiting", justStarted, Look.LargeText)

    @Test fun gpsOff() = screen(
        "gps-off", recording.copy(current = trek(walk(), mode = TrackingMode.Performance), isGpsOn = false), Look.Light,
    )

    @Test fun gpsOffDark() = screen("gps-off", recording.copy(isGpsOn = false), Look.Dark)

    @Test fun sosActive() = screen("sos-active", recording.copy(isSosActive = true), Look.Light)

    @Test fun interruptedLight() = screen("interrupted", recording.copy(isRecording = false), Look.Light)

    @Test fun interruptedDark() = screen("interrupted", recording.copy(isRecording = false), Look.Dark)

    @Test fun interruptedLarge() = screen("interrupted", recording.copy(isRecording = false), Look.LargeText)

    @Test fun interruptedSideways() = screen("interrupted", recording.copy(isRecording = false), Look.Sideways)

    @Test fun aloneDark() = screen("alone", recording.copy(company = company(TrekCompany.OnlyMe)), Look.Dark)

    @Test fun noneChosen() = screen("none-chosen", recording.copy(company = company(null)), Look.Light)

    private fun sheet(name: String, look: Look, content: @Composable () -> Unit) = picture(name, look) {
        InApp(look) {
            Box(Modifier.fillMaxSize().background(LocalPageColors.current.ground)) { SheetContent(null) { content() } }
        }
    }

    private fun question(name: String, look: Look, company: Company, question: CompanyQuestion) = sheet(name, look) {
        CompanyContent(company, 0, question, onCancel = {}, onChoose = {})
    }

    @Test fun startLight() = question("company-start", Look.Light, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun startDark() = question("company-start", Look.Dark, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun startLarge() =
        question("company-start", Look.LargeText, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun startSideways() =
        question("company-start", Look.Sideways, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun changeLight() = question("company-change", Look.Light, together, CompanyQuestion.Change)

    @Test fun lostLight() = question("company-lost", Look.Light, together.copy(chosen = null), CompanyQuestion.Lost)

    @Test fun lostLarge() =
        question("company-lost", Look.LargeText, together.copy(chosen = null), CompanyQuestion.Lost)

    @Test fun contactLight() = sheet("contact", Look.Light) { ContactContent(true, "", {}, true, {}, {}) }

    @Test fun contactDark() = sheet("contact", Look.Dark) { ContactContent(true, "", {}, true, {}, {}) }

    @Test fun contactLarge() = sheet("contact", Look.LargeText) { ContactContent(true, "", {}, true, {}, {}) }

    private fun titled(
        name: String, look: Look, title: String, direction: LayoutDirection = LayoutDirection.Ltr,
        content: @Composable () -> Unit,
    ) = picture(name, look) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Box(Modifier.background(LocalPageColors.current.ground).padding(top = 24.dp)) {
                SheetContent(title) { content() }
            }
        }
    }

    private fun finish(look: Look) = titled("finish", look, "Finish this trek?") { FinishContent({}, {}) }

    @Test fun finishLight() = finish(Look.Light)

    @Test fun finishDark() = finish(Look.Dark)

    @Test fun finishLarge() = finish(Look.LargeText)

    @Test fun finishSideways() = finish(Look.Sideways)

    @Test fun finishRightToLeft() =
        titled("finish-right-to-left", Look.Light, "Finish this trek?", LayoutDirection.Rtl) { FinishContent({}, {}) }

    private fun locationOff(look: Look) =
        titled("location-off", look, "Location is off") { LocationOffContent({}, {}) }

    @Test fun locationOffLight() = locationOff(Look.Light)

    @Test fun locationOffDark() = locationOff(Look.Dark)

    @Test fun locationOffLarge() = locationOff(Look.LargeText)

    @Test fun locationOffSideways() = locationOff(Look.Sideways)

    @Test fun permissionLight() = screen("permission", nothing, Look.Light, isAllowed = false)

    @Test fun permissionDark() = screen("permission", nothing, Look.Dark, isAllowed = false)

    @Test fun permissionLarge() = screen("permission", nothing, Look.LargeText, isAllowed = false)

    @Test fun permissionSideways() = screen("permission", nothing, Look.Sideways, isAllowed = false)

    @Test fun permissionFirst() = picture("permission-first", Look.Light) {
        PermissionExplanation({ Sos(it) }, denied = false, onAllow = {}, onSettings = {})
    }

    @Test fun checkLight() = picture("check", Look.Light) { InApp(Look.Light) { Check(open = 2) } }

    @Test fun checkDark() = picture("check", Look.Dark) { InApp(Look.Dark) { Check(open = 2) } }

    @Test fun checkLarge() = picture("check", Look.LargeText) { InApp(Look.LargeText) { Check(open = 2) } }

    @Test fun checkSideways() = picture("check", Look.Sideways) { InApp(Look.Sideways) { Check(open = 2) } }

    private fun push(name: String, look: Look, state: PushState, test: TestAlarm?, first: Int = 0) =
        picture("check-push-$name", look) {
            InApp(look) {
                TrekCheckScreen(
                    listOfNotNull(pushCheck(state, Intent())), onSettings = {}, rememberLazyListState(first),
                    test = test, hasAutostart = true,
                )
            }
        }

    @Test fun pushNotAsked() = push("not-asked", Look.Light, PushState.NotAsked, null)

    @Test fun pushRefusedDark() = push("refused", Look.Dark, PushState.Refused, null)

    @Test fun pushRefusedLarge() = push("refused", Look.LargeText, PushState.Refused, null)

    @Test fun pushNoGoogle() = push("no-google", Look.Light, PushState.NoGoogle, null)

    @Test fun pushTest() = push("test", Look.Light, PushState.Ready, TestAlarm.No)

    @Test fun pushTestDark() = push("test", Look.Dark, PushState.Ready, TestAlarm.Sent)

    @Test fun pushTestLarge() = push("test", Look.LargeText, PushState.Ready, TestAlarm.Sent, first = 2)

    private fun privacyGoogle(look: Look) = picture("privacy-google", look) {
        InApp(look) { PrivacyScreen(rememberLazyListState(5)) }
    }

    @Test fun privacyGoogleLight() = privacyGoogle(Look.Light)

    @Test fun privacyGoogleDark() = privacyGoogle(Look.Dark)

    @Test fun privacyGoogleLarge() = privacyGoogle(Look.LargeText)

    @Test fun checkReady() = picture("check-ready", Look.Light) { InApp(Look.Light) { Check(open = 0) } }

    @Test fun privacyLight() = picture("privacy", Look.Light) { InApp(Look.Light) { PrivacyScreen() } }

    @Test fun privacyDark() = picture("privacy", Look.Dark) { InApp(Look.Dark) { PrivacyScreen() } }

    @Test fun privacyLarge() = picture("privacy", Look.LargeText) { InApp(Look.LargeText) { PrivacyScreen() } }

    @Test fun privacySideways() = picture("privacy", Look.Sideways) { InApp(Look.Sideways) { PrivacyScreen() } }

    @Test fun privacyMiddle() = picture("privacy-middle", Look.Light) {
        InApp(Look.Light) { PrivacyScreen(rememberLazyListState(2)) }
    }

    @Test fun privacyEnd() = picture("privacy-end", Look.Light) {
        InApp(Look.Light) { PrivacyScreen(rememberLazyListState(9)) }
    }

    @Test fun privacyLargeEnd() = picture("privacy-end", Look.LargeText) {
        InApp(Look.LargeText) { PrivacyScreen(rememberLazyListState(9)) }
    }

    @Test fun checkEnd() = picture("check-end", Look.Dark) {
        InApp(Look.Dark) { Check(open = 2, rememberLazyListState(9)) }
    }

    @Test fun cardLight() = picture("card", Look.Light) { Card() }

    @Test fun cardDark() = picture("card", Look.Dark) { Card() }

    @Test fun cardLarge() = picture("card", Look.LargeText) { Card() }

    @Test fun cardSideways() = picture("card", Look.Sideways) { Card() }
}

@Composable
private fun Sos(modifier: Modifier = Modifier) = Box(
    modifier.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape), Alignment.Center,
) { Text("SOS", color = Color.White) }

@Composable
private fun Trek(state: TrekState, open: Int, isAllowed: Boolean) = TrekScreen(
    state, isAllowed, isDenied = !isAllowed, sosButton = { Sos(it) }, checkButton = { TrekCheckKey(open) {} },
    onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _ -> }, onFinish = {},
    onFinishInterrupted = {}, onCompany = {}, hasContact = true, onContact = {}, background = Dispatchers.Unconfined,
)

@Composable
private fun Check(open: Int, list: LazyListState = rememberLazyListState()) = TrekCheckScreen(
    listOf(
        Check(R.string.check_battery_setting, open < 2, R.string.check_battery_setting_advice, Intent()),
        Check(R.string.check_location, true, R.string.check_location_advice, Intent()),
        Check(R.string.check_location_on, true, R.string.check_location_on_advice, Intent()),
        Check(R.string.check_notifications, true, R.string.check_notifications_advice, Intent()),
        Check(R.string.check_battery_level, open < 1, R.string.check_battery_level_advice, null),
    ),
    onSettings = {}, list,
)

/** The tapped marker is remembered inside the screen, so the card is laid on a map of its own. */
@Composable
private fun Card() = MapAndPanel(
    map = {
        OnTheMap(
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceDim),
            keys = {
                MapButton(com.trektalk.design.R.drawable.ic_my_location, "", {})
            },
            card = {
                MarkerCard(
                    Marker(1, "Meera Balasubramanian", 32.21, 77.3, null, 14, 0, MarkerLook.Fading),
                    Whereabouts(340, TrackPoint(1, 1, 0, 32.2, 77.3, 5f, null, null, null)), onClose = {},
                )
            },
        )
    },
    panel = {}, actions = {}, corner = { Sos() },
)
