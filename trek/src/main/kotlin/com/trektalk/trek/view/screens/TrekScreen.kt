package com.trektalk.trek.view.screens

import android.Manifest
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.trektalk.design.components.MapAndSheet
import com.trektalk.design.components.MapMarker
import com.trektalk.design.components.MapMarkerLook
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.SheetSlide
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.TrackMap
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.trek.R
import com.trektalk.trek.view.components.CompanyKey
import com.trektalk.trek.view.components.CompanyQuestions
import com.trektalk.trek.view.components.CompanyStep
import com.trektalk.trek.view.components.FinishSheet
import com.trektalk.trek.view.components.JoinSheet
import com.trektalk.trek.view.components.JoinWays
import com.trektalk.trek.view.components.LocationOffSheet
import com.trektalk.trek.view.components.MarkerCard
import com.trektalk.trek.view.components.ModeSheet
import com.trektalk.trek.view.components.PermissionExplanation
import com.trektalk.trek.view.components.PersonSlot
import com.trektalk.trek.view.components.PhaseActions
import com.trektalk.trek.view.components.PhaseContent
import com.trektalk.trek.view.components.RecordingStrip
import com.trektalk.trek.view.components.TrekCheckButton
import com.trektalk.trek.view.components.TrekCheckKey
import com.trektalk.trek.view.components.TrekKey
import com.trektalk.trek.view.components.TrekPhase
import com.trektalk.trek.view.components.WhoSheet
import com.trektalk.trek.view.components.hasRoomForClimb
import com.trektalk.trek.view.components.phase
import com.trektalk.trek.view.components.rememberClimb
import com.trektalk.trek.view.components.rememberMountain
import com.trektalk.trek.view.components.sinkingGround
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
    var allowed by remember { mutableStateOf(context.hasPreciseLocation()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var locationOff by remember { mutableStateOf(false) }

    // The permission can also be changed in Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = context.hasPreciseLocation() }

    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        allowed = context.hasPreciseLocation()
        denied = !allowed
        // Notifications were asked for together with the location.
        pushViewModel.look()
    }

    TrekScreen(
        state = state,
        isAllowed = allowed,
        isDenied = denied,
        sosButton = sosButton,
        checkButton = { TrekCheckButton(push.push, onCheck) },
        onAllow = { permissionRequest.launch(requiredPermissions()) },
        onSettings = context::openAppSettings,
        onFollowPhone = viewModel::followPhone,
        mayStart = {
            val isOn = context.getSystemService(LocationManager::class.java).isLocationEnabled
            locationOff = !isOn
            isOn
        },
        onStart = { mode, company, asked ->
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            viewModel.start(mode, company, asked)
            sosViewModel.trekStarted()
        },
        onCompany = viewModel::changeCompany,
        joinWays = JoinWays(
            onAsk = viewModel::askToJoin,
            onJoin = { roomId, mode ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                viewModel.join(roomId, mode)
                sosViewModel.trekStarted()
            },
            onNotComing = viewModel::notComing,
            onAnswered = viewModel::joinAnswered,
        ),
        hasContact = hasContact,
        onContact = sosViewModel::setEmergencyNumber,
        onContactName = sosViewModel::nameFirstContact,
        textsItself = textsItself,
        onFinish = viewModel::finish,
        onFinishInterrupted = viewModel::finishInterrupted,
        usualMode = usualMode,
        onChangeMode = viewModel::changeMode,
        onLook = {
            onTrek(it)
            viewModel.closeSaved()
        },
        onCloseSaved = viewModel::closeSaved,
    )
    LocationOffSheet(allowed && locationOff, state.isSosActive, sosButton, onClose = { locationOff = false })
}

@Composable
fun TrekScreen(
    state: TrekState,
    isAllowed: Boolean,
    isDenied: Boolean,
    sosButton: @Composable (Modifier) -> Unit,
    checkButton: @Composable () -> Unit,
    onAllow: () -> Unit,
    onSettings: () -> Unit,
    onFollowPhone: () -> Unit,
    onStart: (TrackingMode, TrekCompany, asked: Set<Long>?) -> Unit,
    onFinish: () -> Unit,
    onFinishInterrupted: () -> Unit,
    onCompany: (TrekCompany, asked: Set<Long>?) -> Unit,
    hasContact: Boolean,
    onContact: (String) -> Unit,
    mayStart: () -> Boolean = { true },
    usualMode: TrackingMode? = null,
    background: CoroutineContext = Dispatchers.Default,
    textsItself: Boolean = false,
    onChangeMode: (TrackingMode) -> Unit = {},
    onContactName: (String) -> Unit = {},
    joinWays: JoinWays = JoinWays(),
    onLook: (Long) -> Unit = {},
    onCloseSaved: () -> Unit = {},
) {
    // Null until a mode is chosen here, which is asked without a usual one and counts for one trek only.
    var chosen by rememberSaveable { mutableStateOf<TrackingMode?>(null) }
    val mode = usualMode ?: chosen ?: TrackingMode.Endurance
    val asked = mode.takeIf { usualMode == null }
    // The trek that the question about finishing is for.
    var finishing by rememberSaveable { mutableStateOf<Long?>(null) }
    var recenter by remember { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var step by rememberSaveable { mutableStateOf(CompanyStep.None) }
    // The squad whose list of people is open.
    var who by rememberSaveable { mutableStateOf<String?>(null) }

    // While a finger holds SOS, nothing around it may change. Holding it can start a recording, for example. When the
    // finger is lifted, all catches up. Only the questions below follow the state itself, because an SOS closes them.
    val seen = keptDuringSos(state)
    // The place of SOS, and whether the question for the location was just there. Read while drawing only.
    val sosPlace = remember { arrayOf(Rect.Zero) }
    val refused = remember { booleanArrayOf(false) }
    val placedSos: @Composable (Modifier) -> Unit = { place ->
        sosButton(place.onGloballyPositioned { sosPlace[0] = it.boundsInRoot() })
    }
    if (!keptDuringSos(isAllowed)) {
        refused[0] = true
        PermissionExplanation(placedSos, keptDuringSos(isDenied), unlessSosHeld(onAllow), unlessSosHeld(onSettings))
        return
    }

    val phase = seen.phase(asked)
    // Another finger could press a button that no longer fits.
    val latest by rememberUpdatedState(state.phase(asked))
    val isRecording = phase is TrekPhase.Recording
    LaunchedEffect(isRecording) { if (isRecording) chosen = null }
    // Pushed down, so that the map is free.
    var isChangingMode by rememberSaveable { mutableStateOf(false) }
    var isSmall by rememberSaveable(seen.current?.trek?.id) { mutableStateOf(false) }
    val points = seen.current?.points
    val trail = remember(points) { points.orEmpty().map { MapPoint(it.latitude, it.longitude) } }
    val members = seen.whereabouts.markers
    val markers = remember(members) { members.map { it.toMapMarker() } }
    val focus = seen.focus?.let { MapPoint(it.latitude, it.longitude) }
    // It changes every second. As a state, only the card that shows it is drawn again.
    val whereabouts = rememberUpdatedState(seen.whereabouts)
    val hasClimb = hasRoomForClimb()
    val climb = rememberClimb(if (isRecording && hasClimb) points else null, background)
    val mountain = rememberMountain(seen.saved.takeIf { phase is TrekPhase.Saved }, background)

    MapAndSheet(
        modifier = Modifier.sinkingGround({ refused[0].also { refused[0] = false } }) { sosPlace[0] },
        map = { covered ->
            TrackMap(
                points = trail,
                followPosition = true,
                recenter = recenter,
                markers = markers,
                onMarker = { if (!SosTouch.isHeld) selected = it },
                focus = focus,
                covered = covered,
                // As usual during an own SOS, because a face says nothing then.
                ownPicture = seen.ownPicture.takeUnless { seen.isSosActive },
            )
        },
        sheet = {
            PhaseContent(
                phase, { latest }, onMode = { chosen = it }, checkButton, climb.takeIf { hasClimb },
                onChangeMode = { isChangingMode = true }, mountain, now = { whereabouts.value.now },
                onJoin = { joinWays.onAsk(it.roomId) },
                onWho = { who = state.company.treksToJoin.firstOrNull()?.roomId },
            )
        },
        actions = {
            PhaseActions(
                phase, { latest },
                onStart = {
                    if (mayStart()) {
                        // An unfinished trek goes on with the company it had, if it had one.
                        val old = state.company.chosen.takeIf { phase !is TrekPhase.Before }
                        if (old == null) step = CompanyStep.Start else onStart(mode, old, null)
                    }
                },
                onFinish = { finishing = state.current?.trek?.id }, onFinishInterrupted,
                onLook, onCloseSaved,
            )
        },
        sosButton = placedSos,
        slide = (phase as? TrekPhase.Recording)?.let { SheetSlide(isSmall, { isSmall = it }) { RecordingStrip(it) } },
        start = {
            PersonOr(whereabouts, selected, onClose = unlessSosHeld { selected = null }) {
                if (isRecording && seen.company.isKnown) {
                    CompanyKey(
                        seen.company, canChange = !seen.isSosActive && seen.company.squads.isNotEmpty(),
                        // Not while it makes way for a person's card.
                        onChange = unlessSosHeld {
                            val squad = state.company.chosenSquad
                            when {
                                selected != null -> Unit
                                squad?.trek?.isMine == true -> who = squad.roomId
                                else -> step = CompanyStep.Change
                            }
                        },
                    )
                }
                val before = (phase as? TrekPhase.Before)?.onTrek
                val trek = before?.trek
                if (trek != null) {
                    TrekKey(before, trek, unlessSosHeld { if (selected == null) who = before.roomId })
                }
            }
        },
        sign = {
            PillSign(
                DesignR.drawable.ic_my_location, stringResource(R.string.my_location),
                onClick = {
                    onFollowPhone()
                    recenter++
                },
            )
        },
    )

    CompanyQuestions(
        step, { step = it }, state, isContinuing = state.current != null, hasContact, sosButton,
        onStart = { company, asked -> onStart(mode, company, asked) }, onCompany, onContact, textsItself,
        onContactName,
    )
    // One question at a time. A tapped notification can come while another one is open.
    val isAsking = step != CompanyStep.None || who != null || isChangingMode || finishing != null
    LaunchedEffect(state.joiningRoomId) {
        if (state.joiningRoomId != null) {
            SosTouch.awaitEnd()
            step = CompanyStep.None
            who = null
            isChangingMode = false
            finishing = null
        }
    }
    if (!isAsking) {
        JoinSheet(
            state, usualMode, sosButton, joinWays, mayStart,
            onContinue = {
                val old = state.company.chosen
                if (old == null) {
                    joinWays.onAnswered()
                    step = CompanyStep.Start
                } else {
                    onStart(mode, old, null)
                }
            },
            onFinishInterrupted,
        )
    }
    WhoSheet(
        who, state, sosButton, onClose = { who = null }, onChange = { step = CompanyStep.Change },
        onJoin = joinWays.onAsk,
    )
    ModeSheet(isChangingMode, state, sosButton, onChangeMode, onClose = { isChangingMode = false })
    FinishSheet(finishing, state, sosButton, onFinish, onClose = { finishing = null })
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
            isAllowed = true, isDenied = false, sosButton = {}, checkButton = { TrekCheckKey(2) {} },
            onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _, _ -> }, onFinish = {},
            onFinishInterrupted = {}, onCompany = { _, _ -> }, hasContact = true, onContact = {},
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
