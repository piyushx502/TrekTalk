package com.trektalk.trek.view.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.trek.R
import com.trektalk.trek.view.components.*
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers

@Composable
fun TrekRoute(
    viewModel: TrekViewModel, sosViewModel: SosViewModel, pushViewModel: PushViewModel, usualMode: TrackingMode?,
    sosButton: @Composable (Modifier) -> Unit, onCheck: () -> Unit, onTrek: (Long) -> Unit,
) {
    val push by pushViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sos = sosViewModel.state.collectAsStateWithLifecycle()
    // The state changes every second, because it has a clock.
    val hasContact by remember(sos) { derivedStateOf { sos.value.emergencyNumber.isNotEmpty() } }
    val textsItself by remember(sos) { derivedStateOf { sos.value.textsItself } }
    // Notifications are asked for together with the location.
    val location = rememberLocationAccess(onAnswered = pushViewModel::look)
    var locationOff by remember { mutableStateOf(false) }

    TrekScreen(
        state,
        TrekUser(location.isAllowed, location.isDenied, hasContact, textsItself, usualMode),
        TrekActions(
            onAllow = location.ask,
            onSettings = context::openAppSettings,
            onFollowPhone = viewModel::followPhone,
            mayStart = {
                locationOff = !context.isLocationOn()
                !locationOff
            },
            onStart = { mode, company, asked ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                viewModel.start(mode, company, asked)
                sosViewModel.trekStarted()
            },
            onCompany = viewModel::changeCompany,
            onChangeMode = viewModel::changeMode,
            onFinish = viewModel::finish,
            onFinishInterrupted = viewModel::finishInterrupted,
            onLook = {
                onTrek(it)
                viewModel.closeSaved()
            },
            onCloseSaved = viewModel::closeSaved,
            onContact = sosViewModel::setEmergencyNumber,
            onContactName = sosViewModel::nameFirstContact,
            onTrail = viewModel::tapTrail,
            join = JoinWays(
                onAsk = viewModel::askToJoin,
                onJoin = { roomId, mode ->
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    viewModel.join(roomId, mode)
                    sosViewModel.trekStarted()
                },
                onNotComing = viewModel::notComing,
                onAnswered = viewModel::joinAnswered,
            ),
        ),
        sosButton, checkButton = { TrekCheckButton(push.push, onCheck) },
    )
    LocationOffSheet(
        location.isAllowed && locationOff, state.isSosActive, sosButton, onClose = { locationOff = false },
    )
}

/** Whether the app may know the location. [ask] opens the question of Android. */
private class LocationAccess(val isAllowed: Boolean, val isDenied: Boolean, val ask: () -> Unit)

@Composable
private fun rememberLocationAccess(onAnswered: () -> Unit): LocationAccess {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.hasPreciseLocation()) }
    var denied by rememberSaveable { mutableStateOf(false) }

    // The permission can also be changed in Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = context.hasPreciseLocation() }

    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = context.hasPreciseLocation()
        denied = !allowed
        onAnswered()
    }
    return LocationAccess(allowed, denied) { question.launch(requiredPermissions()) }
}

@Composable
fun TrekScreen(
    state: TrekState, user: TrekUser, actions: TrekActions, sosButton: @Composable (Modifier) -> Unit,
    checkButton: @Composable () -> Unit, background: CoroutineContext = Dispatchers.Default,
) {
    val open = rememberTrekOpen()

    // While a finger holds SOS, nothing around it may change. Holding it can start a recording, for example. When the
    // finger is lifted, all catches up. Only the questions below follow the state itself, because an SOS closes them.
    val seen = keptDuringSos(state)
    // The place of SOS, and whether the question for the location was just there. Read while drawing only.
    val sosPlace = remember { arrayOf(Rect.Zero) }
    val refused = remember { booleanArrayOf(false) }
    val placedSos: @Composable (Modifier) -> Unit = { place ->
        sosButton(place.onGloballyPositioned { sosPlace[0] = it.boundsInRoot() })
    }
    if (!keptDuringSos(user.isAllowed)) {
        refused[0] = true
        // It belongs to a trek that is measured, so it must not come back by itself later.
        LaunchedEffect(Unit) { open.isChangingMode = false }
        PermissionExplanation(
            placedSos, keptDuringSos(user.isDenied), unlessSosHeld(actions.onAllow), unlessSosHeld(actions.onSettings),
        )
        return
    }
    TrekPage(
        state, seen, user, open, actions, placedSos, checkButton, background,
        Modifier.sinkingGround({ refused[0].also { refused[0] = false } }) { sosPlace[0] },
    )
    TrekQuestions(state, user, open, actions, sosButton)
}

/** The map, and the trek in the sheet over it. [seen] is the [state] that stands still while a finger holds SOS. */
@Composable
private fun TrekPage(
    state: TrekState, seen: TrekState, user: TrekUser, open: TrekOpen, actions: TrekActions,
    sosButton: @Composable (Modifier) -> Unit, checkButton: @Composable () -> Unit, background: CoroutineContext,
    modifier: Modifier,
) {
    val mode = open.mode(user)
    val asked = mode.takeIf { user.usualMode == null }
    val phase = seen.phase(asked)
    // Another finger could press a button that no longer fits.
    val latest by rememberUpdatedState(state.phase(asked))
    val isRecording = phase is TrekPhase.Recording
    LaunchedEffect(isRecording) { if (isRecording) open.chosenMode = null }
    // Pushed down, so that the map is free.
    var isSmall by rememberSaveable(seen.current?.trek?.id) { mutableStateOf(false) }
    // It changes every second. As a state, only the card that shows it is drawn again.
    val whereabouts = rememberUpdatedState(seen.whereabouts)
    val hasClimb = hasRoomForClimb()
    val climb = rememberClimb(if (isRecording && hasClimb) seen.current?.points else null, background)
    val mountain = rememberMountain(seen.saved.takeIf { phase is TrekPhase.Saved }, background)
    val onStart: () -> Unit = {
        if (actions.mayStart()) {
            // An unfinished trek goes on with the company it had, if it had one.
            val old = state.company.chosen.takeIf { phase !is TrekPhase.Before }
            if (old == null) open.step = CompanyStep.Start else actions.onStart(mode, old, null)
        }
    }

    MapAndSheet(
        modifier = modifier,
        map = { covered ->
            PeopleMap(seen, covered, open.recenter) { tapped ->
                if (SosTouch.isHeld) return@PeopleMap
                val isShown = tapped in seen.trails
                if (!isShown || tapped == open.selected) open.selected = tapped.takeUnless { isShown }
                tapped?.let(actions.onTrail)
            }
        },
        sheet = {
            PhaseContent(
                phase, { latest }, open, actions, checkButton, climb.takeIf { hasClimb }, mountain,
                now = { whereabouts.value.now },
            )
        },
        actions = {
            PhaseActions(phase, { latest }, actions, onStart, onFinish = { open.finishing = state.current?.trek?.id })
        },
        sosButton = sosButton,
        slide = (phase as? TrekPhase.Recording)?.let { SheetSlide(isSmall, { isSmall = it }) { RecordingStrip(it) } },
        start = { SquadSign(state, seen, phase, whereabouts, open) },
        sign = {
            PillSign(
                DesignR.drawable.ic_my_location, stringResource(R.string.my_location),
                onClick = {
                    actions.onFollowPhone()
                    open.recenter++
                },
            )
        },
    )
}

/** The own way and the people of the squad. */
@Composable
private fun PeopleMap(seen: TrekState, covered: Covered, recenter: Int, onMarker: (Long?) -> Unit) {
    val points = seen.current?.points
    val trail = remember(points) { points.orEmpty().map { MapPoint(it.latitude, it.longitude) } }
    val members = seen.whereabouts.markers
    val trails = seen.trails
    val colors = friendColors(seen.company.squads.map { it.members })
    val markers = remember(members, trails.keys, colors) {
        members.map { it.toMapMarker().copy(color = colors[it.senderId].takeIf { _ -> it.senderId in trails }) }
    }
    val lines = remember(trails, colors) {
        trails.flatMap { (id, parts) -> colors[id]?.let { trailLines(parts, it) }.orEmpty() }
    }
    val focus = seen.focus?.let { MapPoint(it.latitude, it.longitude) }
    TrackMap(
        points = trail,
        followPosition = true,
        recenter = recenter,
        markers = markers,
        onMarker = onMarker,
        focus = focus,
        covered = covered,
        // As usual during an own SOS, because a face says nothing then.
        ownPicture = seen.ownPicture.takeUnless { seen.isSosActive },
        trails = lines,
    )
}

/** The squad of the trek, above the map. */
@Composable
private fun SquadSign(
    state: TrekState, seen: TrekState, phase: TrekPhase, whereabouts: State<Whereabouts>, open: TrekOpen,
) = PersonOr(whereabouts, open.selected, onClose = unlessSosHeld { open.selected = null }) {
    if (phase is TrekPhase.Recording && seen.company.isKnown) {
        CompanyKey(
            seen.company, canChange = !seen.isSosActive && seen.company.squads.isNotEmpty(),
            // Not while it makes way for a person's card.
            onChange = unlessSosHeld {
                val squad = state.company.chosenSquad
                when {
                    open.selected != null -> Unit
                    squad?.trek?.isMine == true -> open.who = squad.roomId
                    else -> open.step = CompanyStep.Change
                }
            },
        )
    }
    val before = (phase as? TrekPhase.Before)?.onTrek
    val trek = before?.trek
    if (trek != null) {
        TrekKey(before, trek, unlessSosHeld { if (open.selected == null) open.who = before.roomId })
    }
}

/** One question at a time. They follow the state itself, because an SOS closes them. */
@Composable
private fun TrekQuestions(
    state: TrekState, user: TrekUser, open: TrekOpen, actions: TrekActions, sosButton: @Composable (Modifier) -> Unit,
) {
    CompanyQuestions(state, user, open, actions, sosButton)
    // A tapped notification can come while another question is open.
    LaunchedEffect(state.joiningRoomId) {
        if (state.joiningRoomId != null) {
            SosTouch.awaitEnd()
            open.closeQuestions()
        }
    }
    if (!open.isAsking) {
        JoinSheet(
            state, user.usualMode, actions, sosButton,
            onContinue = {
                val old = state.company.chosen
                if (old == null) {
                    actions.join.onAnswered()
                    open.step = CompanyStep.Start
                } else {
                    actions.onStart(open.mode(user), old, null)
                }
            },
        )
    }
    WhoSheet(
        open.who, state, sosButton, onClose = { open.who = null }, onChange = { open.step = CompanyStep.Change },
        onJoin = actions.join.onAsk,
    )
    ModeSheet(
        open.isChangingMode, state, sosButton, actions.onChangeMode, onClose = { open.isChangingMode = false },
    )
    FinishSheet(open.finishing, state, sosButton, actions.onFinish, onClose = { open.finishing = null })
}

/**
 * A second finger must not open anything while the first one holds SOS. A question of Android or another page would
 * take the button away from it, and nobody would get the SOS.
 */
private fun unlessSosHeld(action: () -> Unit): () -> Unit = {
    if (!SosTouch.isHeld) action()
}

/** The card of the [selected] person takes the place of the [name] of the squad. */
@Composable
private fun PersonOr(
    whereabouts: State<Whereabouts>, selected: Long?, onClose: () -> Unit, name: @Composable () -> Unit,
) {
    val around = whereabouts.value
    val person = around.markers.find { it.senderId == selected }
    // The card opens out of the place of the name. Where it lies, nothing else moves.
    PersonSlot(person, card = { MarkerCard(it, around, onClose) }, name)
}

private fun Marker.toMapMarker() = MapMarker(
    senderId, name, latitude, longitude, bearing,
    when (look) {
        MarkerLook.Fresh -> MapMarkerLook.Fresh
        MarkerLook.Fading -> MapMarkerLook.Fading
        MarkerLook.Grey -> MapMarkerLook.Grey
        MarkerLook.Sos -> MapMarkerLook.Sos
    },
    picture?.bytes,
)

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

@Composable
private fun Preview(current: TrekView?, isRecording: Boolean, isGpsOn: Boolean = true) = TrekTalkTheme {
    Surface {
        TrekScreen(
            TrekState(current, isRecording, isGpsOn, whereabouts = Whereabouts(0)),
            TrekUser(isAllowed = true, isDenied = false, hasContact = true), NoTrekActions,
            sosButton = {}, checkButton = { TrekCheckKey(2) {} },
        )
    }
}

private fun previewTrek() = TrekView(
    Trek(1, System.currentTimeMillis() - 8_040_000, null, TrackingMode.Endurance),
    emptyList(), TrackStats(8_430.0, 642.0),
)

@ScreenPreviews
@Composable
private fun BeforePreview() = Preview(current = null, isRecording = false)

@ScreenPreviews
@Composable
private fun RecordingPreview() = Preview(previewTrek(), isRecording = true)

@ScreenPreviews
@Composable
private fun LocationOffPreview() = Preview(previewTrek(), isRecording = true, isGpsOn = false)

@ScreenPreviews
@Composable
private fun InterruptedPreview() = Preview(previewTrek(), isRecording = false)
