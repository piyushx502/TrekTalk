package com.trektalk.trek

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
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
import com.trektalk.trek.view.components.JoinCase
import com.trektalk.trek.view.components.JoinContent
import com.trektalk.trek.view.components.LocationOffContent
import com.trektalk.trek.view.components.TrekCheckKey
import com.trektalk.trek.view.components.WhoContent
import com.trektalk.trek.view.components.pushCheck
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckScreen
import com.trektalk.trek.view.screens.TrekScreen
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val PERSON = "Meera Balasubramanian"

/** Among them is each of the drawings T1 to T22 that the owner approved. */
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

    private fun screen(
        name: String, state: TrekState, look: Look, open: Int = 2, isAllowed: Boolean = true,
        isDenied: Boolean = !isAllowed,
    ) = picture(name, look) { MapInApp(look) { Trek(state, open, isAllowed, isDenied) } }

    /** In a window that is not among the looks. The [look] says where the tabs are. */
    private fun window(name: String, qualifiers: String, look: Look, state: TrekState) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TrekTalkTheme { Surface { MapInApp(look) { Trek(state, open = 2) } } }
            }
        }
        rule.waitForIdle()
        save(name, look)
    }

    private fun small(name: String, state: TrekState) =
        window("$name-small", "w360dp-h640dp-notnight-xhdpi", Look.Light, state)

    /** As in the drawings T18 and T19: a usual phone on its side, where the map goes on behind the tabs. */
    private fun wide(name: String, state: TrekState) =
        window("$name-wide", "w844dp-h390dp-land-notnight-xhdpi", Look.Sideways, state)

    private fun tablet(name: String, state: TrekState) =
        window("$name-tablet", "w1000dp-h800dp-land-notnight-xhdpi", Look.Sideways, state)

    /** Also what lies over the page in a window of its own, and in the middle of a movement. */
    private fun saveWindows(name: String, look: Look) {
        val folder = File("build/pictures").apply { mkdirs() }
        val seen = rule.drawWindows()
        File(folder, "$name-${look.name}.png").outputStream().use { seen.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The page with the sheet that a press on [button] opens. */
    private fun asked(name: String, state: TrekState, look: Look, button: String) {
        screen(name, state, look)
        rule.onNodeWithText(button).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        saveWindows(name, look)
    }

    /** Pushed down, so that the map is free. */
    private fun pushedDown(name: String, state: TrekState, look: Look) {
        screen(name, state, look)
        rule.onNodeWithContentDescription("Show only the map").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        save(name, look)
    }

    @Test fun pushedDownLight() = pushedDown("pushed-down", recording, Look.Light)

    @Test fun pushedDownLarge() = pushedDown("pushed-down", recording, Look.LargeText)

    @Test fun pushedDownProblem() = pushedDown("pushed-down-problem", recording.copy(isGpsOn = false), Look.Dark)

    @Test fun beforeLight() = screen("before", nothing, Look.Light)

    @Test fun beforeDark() = screen("before", nothing, Look.Dark)

    @Test fun beforeLarge() = screen("before", nothing, Look.LargeText)

    @Test fun beforeSideways() = screen("before", nothing, Look.Sideways)

    @Test fun beforeAllReady() = screen("before-ready", nothing, Look.Light, open = 0)

    @Test fun beforeSmall() = small("before", nothing)

    @Test fun beforeWide() = wide("before", nothing)

    @Test fun beforeTablet() = tablet("before", nothing)

    @Test fun choosing() = asked("choosing", nothing.copy(company = company(null)), Look.Light, "Start trek")

    @Test fun choosingDark() = asked("choosing", nothing.copy(company = company(null)), Look.Dark, "Start trek")

    @Test fun startingHalfway() {
        var state by mutableStateOf(nothing)
        picture("starting", Look.Light) { InApp(Look.Light) { Trek(state, open = 2) } }
        rule.mainClock.autoAdvance = false
        state = recording
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(250)
        saveWindows("starting", Look.Light)
    }

    @Test fun recordingLight() = screen("recording", recording, Look.Light)

    @Test fun recordingDark() = screen("recording", recording, Look.Dark)

    @Test fun recordingLarge() = screen("recording", recording, Look.LargeText)

    @Test fun recordingSideways() = screen("recording", recording, Look.Sideways)

    @Test fun recordingSmall() = small("recording", recording)

    @Test fun recordingWide() = wide("recording", recording)

    @Test fun recordingTablet() = tablet("recording", recording)

    @Test fun recordingRightToLeft() = picture("recording-right-to-left", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            InApp(Look.Light) { Trek(recording, open = 2) }
        }
    }

    /** A trek that ended at this [hour] in the time of this computer. */
    private fun saved(hour: Int, points: List<TrackPoint> = walk()): TrekState {
        val end = LocalDate.of(2026, 12, 24).atTime(hour, 10).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val view = trek(points)
        return nothing.copy(saved = view.copy(Trek(hour.toLong(), end - 15_000_000, end, TrackingMode.Endurance)))
    }

    /** Over two passes that lie 900 metres higher. */
    private fun passes() = walk().mapIndexed { i, point -> point.copy(altitude = 2_400 + 900 * abs(sin(i / 125.0))) }

    @Test fun savedDay() = screen("saved-day", saved(12), Look.Light)

    @Test fun savedEvening() = screen("saved-evening", saved(18, passes()), Look.Light)

    @Test fun savedNight() = screen("saved-night", saved(22), Look.Light)

    @Test fun savedDarkDay() = screen("saved-day", saved(12, passes()), Look.Dark)

    @Test fun savedDarkEvening() = screen("saved-evening", saved(18), Look.Dark)

    @Test fun savedDark() = screen("saved-night", saved(22), Look.Dark)

    @Test fun savedLarge() = screen("saved", saved(18), Look.LargeText)

    /** The drawing must never push the words out of the card. */
    private fun savedAt(height: Int) {
        window("saved-$height", "w360dp-h${height}dp-notnight-xhdpi", Look.Light, saved(18))
        for (words in listOf("Trek saved", "8.44 km")) {
            val node = rule.onNodeWithText(words, substring = true, useUnmergedTree = true).fetchSemanticsNode()
            assertEquals("$words at $height", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
        }
    }

    @Test fun savedSmall() = savedAt(640)

    @Test fun savedLow() = savedAt(760)

    @Test fun savedUsual() = savedAt(810)

    @Test fun savedHigh() = savedAt(860)

    @Test fun savedWide() = wide("saved", saved(18))

    @Test fun savedTablet() = tablet("saved", saved(18))

    @Test fun savedFlat() =
        screen("saved-flat", saved(9, walk().map { it.copy(altitude = 540.0 + it.id % 9) }), Look.Light)

    @Test fun savedWithoutHeights() =
        screen("saved-no-heights", saved(18, walk().map { it.copy(altitude = null) }), Look.Light)

    @Test fun savedRightToLeft() = picture("saved-right-to-left", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MapInApp(Look.Light) { Trek(saved(18), open = 2) }
        }
    }

    @Test fun finishing() = asked("finishing", recording, Look.Light, "Finish trek")

    @Test fun finishingDark() = asked("finishing", recording, Look.Dark, "Finish trek")

    @Test fun waiting() = screen("waiting", justStarted, Look.Light)

    @Test fun waitingLarge() = screen("waiting", justStarted, Look.LargeText)

    @Test fun gpsOff() = screen(
        "gps-off", recording.copy(current = trek(walk(), mode = TrackingMode.Performance), isGpsOn = false), Look.Light,
    )

    @Test fun gpsOffDark() = screen("gps-off", recording.copy(isGpsOn = false), Look.Dark)

    private val lost = recording.copy(isSquadUnreachable = true)

    @Test fun noConnection() = screen("no-connection", lost, Look.Light)

    @Test fun noConnectionDark() = screen("no-connection", lost, Look.Dark)

    @Test fun noConnectionLarge() = screen("no-connection", lost, Look.LargeText)

    @Test fun noConnectionSideways() = screen("no-connection", lost, Look.Sideways)

    @Test fun noConnectionSmall() = small("no-connection", lost)

    private fun ownSos(look: Look) = picture("sos-active", look) {
        MapInApp(look) {
            Column {
                RedBar()
                Box(Modifier.weight(1f)) { Trek(recording.copy(isSosActive = true), open = 2) }
            }
        }
    }

    @Test fun sosActive() = ownSos(Look.Light)

    @Test fun sosActiveDark() = ownSos(Look.Dark)

    @Test fun sosActiveLarge() = ownSos(Look.LargeText)

    @Test fun sosActiveSideways() = ownSos(Look.Sideways)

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
        CompanyContent(company, 0, question, onCancel = {}, onChoose = { _, _ -> })
    }

    @Test fun startLight() = question("company-start", Look.Light, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun startDark() = question("company-start", Look.Dark, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun startLarge() =
        question("company-start", Look.LargeText, together.copy(chosen = null), CompanyQuestion.Start)

    @Test fun startSideways() =
        question("company-start", Look.Sideways, together.copy(chosen = null), CompanyQuestion.Start)

    private val family = withFamily(null)
    private val running = withFamily(familyTrek(isMine = false))
    private val onTheirTrek = nothing.copy(
        current = trek(walk()), isRecording = true, whereabouts = withPeople,
        company = withFamily(familyTrek(isMine = true), TrekCompany.OneSquad("f")),
    )

    @Test fun ticksLight() = question("company-ticks", Look.Light, family, CompanyQuestion.Start)

    @Test fun ticksDark() = question("company-ticks", Look.Dark, family, CompanyQuestion.Start)

    @Test fun ticksLarge() = question("company-ticks", Look.LargeText, family, CompanyQuestion.Start)

    @Test fun ticksSideways() = question("company-ticks", Look.Sideways, family, CompanyQuestion.Start)

    @Test fun runningLight() = question("company-running", Look.Light, running, CompanyQuestion.Start)

    @Test fun runningDark() = question("company-running", Look.Dark, running, CompanyQuestion.Start)

    @Test fun runningLarge() = question("company-running", Look.LargeText, running, CompanyQuestion.Start)

    private fun join(name: String, look: Look, case: JoinCase, mode: TrackingMode? = null) = sheet(name, look) {
        JoinContent(case, running.squads[0], "Sunday hikers", mode, {}, {}, {})
    }

    @Test fun joinLight() = join("join", Look.Light, JoinCase.Join)

    @Test fun joinDark() = join("join", Look.Dark, JoinCase.Join)

    @Test fun joinLarge() = join("join", Look.LargeText, JoinCase.Join, TrackingMode.Endurance)

    @Test fun joinSideways() = join("join", Look.Sideways, JoinCase.Join, TrackingMode.Endurance)

    @Test fun joinGoesOn() = join("join-goes-on", Look.Light, JoinCase.GoesOn)

    @Test fun joinUnfinished() = join("join-unfinished", Look.Light, JoinCase.Unfinished)

    @Test fun joinOver() = join("join-over", Look.Light, JoinCase.Over)

    private fun who(look: Look) = sheet("who", look) {
        WhoContent(onTheirTrek.company.squads[0], familyTrek(isMine = true), onTheirTrek, {}, {})
    }

    @Test fun whoLight() = who(Look.Light)

    @Test fun whoDark() = who(Look.Dark)

    @Test fun whoLarge() = who(Look.LargeText)

    @Test fun togetherLight() = screen("together", onTheirTrek, Look.Light)

    @Test fun togetherDark() = screen("together", onTheirTrek, Look.Dark)

    @Test fun togetherLarge() = screen("together", onTheirTrek, Look.LargeText)

    private val atHome = nothing.copy(company = running, whereabouts = withPeople)

    @Test fun atHomeLight() = screen("at-home", atHome, Look.Light)

    @Test fun atHomeDark() = screen("at-home", atHome, Look.Dark)

    @Test fun atHomeLarge() = screen("at-home", atHome, Look.LargeText)

    @Test fun atHomeSideways() = screen("at-home", atHome, Look.Sideways)

    @Test fun atHomeSmall() = small("at-home", atHome)

    @Test fun atHomeSilent() = screen(
        "at-home-silent", atHome.copy(company = withFamily(familyTrek(isMine = false, silentSince = 1_000))),
        Look.Light,
    )

    @Test fun joining() = asked("joining", atHome.copy(joiningRoomId = "f"), Look.Light, "Not now")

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

    private fun permissionFirst(look: Look) =
        screen("permission-first", nothing, look, isAllowed = false, isDenied = false)

    @Test fun permissionFirstLight() = permissionFirst(Look.Light)

    @Test fun permissionFirstDark() = permissionFirst(Look.Dark)

    @Test fun permissionFirstLarge() = permissionFirst(Look.LargeText)

    @Test fun permissionFirstSideways() = permissionFirst(Look.Sideways)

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

    private fun card(look: Look) {
        val around = Whereabouts(
            340, TrackPoint(1, 1, 0, 32.2, 77.3, 5f, null, null, null),
            listOf(Marker(7, PERSON, 32.21, 77.3, null, 14, 0, MarkerLook.Fading)),
        )
        screen("card", recording.copy(whereabouts = around), look)
        rule.openPerson(PERSON)
        save("card", look)
    }

    @Test fun cardLight() = card(Look.Light)

    @Test fun cardDark() = card(Look.Dark)

    @Test fun cardLarge() = card(Look.LargeText)

    @Test fun cardSideways() = card(Look.Sideways)
}

/** It grows with the text, as the real one does. */
@Composable
private fun Sos(modifier: Modifier = Modifier) = Box(
    modifier.sizeIn(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape).padding(horizontal = 26.dp),
    Alignment.Center,
) { Text("SOS", color = Color.White, style = MaterialTheme.typography.titleMedium) }

/** Stands in for the bar of the own SOS, which belongs to another part of the app. */
@Composable
private fun RedBar() = Text(
    "Your SOS: Ravi has seen it", Modifier.fillMaxWidth().background(SosRed).padding(Space.l), Color.White,
    style = MaterialTheme.typography.titleSmall,
)

@Composable
private fun Trek(state: TrekState, open: Int, isAllowed: Boolean = true, isDenied: Boolean = !isAllowed) = TrekScreen(
    state, isAllowed, isDenied, sosButton = { Sos(it) }, checkButton = { TrekCheckKey(open) {} },
    onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _, _ -> }, onFinish = {},
    onFinishInterrupted = {}, onCompany = { _, _ -> }, hasContact = true, onContact = {},
    background = Dispatchers.Unconfined,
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
