package com.trektalk.trek.view.screens

import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MapAndPanel
import com.trektalk.design.components.MapButton
import com.trektalk.design.components.MapMarker
import com.trektalk.design.components.MapMarkerLook
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.Question
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.TrackMap
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.components.openSettings
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.trek.R
import com.trektalk.trek.view.components.CompanyKey
import com.trektalk.trek.view.components.CompanyQuestions
import com.trektalk.trek.view.components.CompanyStep
import com.trektalk.trek.view.components.MarkerCard
import com.trektalk.trek.view.components.OnTheMap
import com.trektalk.trek.view.components.PermissionExplanation
import com.trektalk.trek.view.components.PhaseActions
import com.trektalk.trek.view.components.PhasePanel
import com.trektalk.trek.view.components.PhaseReadout
import com.trektalk.trek.view.components.TrekCheckButton
import com.trektalk.trek.view.components.TrekPhase
import com.trektalk.trek.view.components.hasRoomForClimb
import com.trektalk.trek.view.components.phase
import com.trektalk.trek.view.components.rememberClimb
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers

@Composable
fun TrekRoute(
    viewModel: TrekViewModel, sosViewModel: SosViewModel, usualMode: TrackingMode,
    sosButton: @Composable (Modifier) -> Unit, onCheck: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sos = sosViewModel.state.collectAsStateWithLifecycle()
    // The state changes every second, because it has a clock.
    val hasContact by remember(sos) { derivedStateOf { sos.value.emergencyNumber.isNotEmpty() } }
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
    }

    TrekScreen(
        state = state,
        isAllowed = allowed,
        isDenied = denied,
        sosButton = sosButton,
        checkButton = { TrekCheckButton(onCheck) },
        onAllow = { permissionRequest.launch(requiredPermissions()) },
        onSettings = context::openAppSettings,
        onFollowPhone = viewModel::followPhone,
        mayStart = {
            val isOn = context.getSystemService(LocationManager::class.java).isLocationEnabled
            locationOff = !isOn
            isOn
        },
        onStart = { mode, company ->
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            viewModel.start(mode, company)
            sosViewModel.trekStarted()
        },
        onCompany = viewModel::changeCompany,
        hasContact = hasContact,
        onContact = sosViewModel::setEmergencyNumber,
        onFinish = viewModel::finish,
        onFinishInterrupted = viewModel::finishInterrupted,
        usualMode = usualMode,
    )
    if (allowed && locationOff) {
        Question(
            title = stringResource(R.string.location_off_title),
            text = stringResource(R.string.location_off_text),
            confirm = stringResource(DesignR.string.open_settings),
            dismiss = stringResource(DesignR.string.cancel),
            onConfirm = { context.openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
            onClose = { locationOff = false },
        )
    }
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
    onStart: (TrackingMode, TrekCompany) -> Unit,
    onFinish: () -> Unit,
    onFinishInterrupted: () -> Unit,
    onCompany: (TrekCompany) -> Unit,
    hasContact: Boolean,
    onContact: (String) -> Unit,
    mayStart: () -> Boolean = { true },
    usualMode: TrackingMode = TrackingMode.Endurance,
    background: CoroutineContext = Dispatchers.Default,
) {
    val haptics = LocalHapticFeedback.current
    // Null until another mode than the usual one is chosen, which counts for one trek only.
    var chosen by rememberSaveable { mutableStateOf<TrackingMode?>(null) }
    val mode = chosen ?: usualMode
    var confirmFinish by remember { mutableStateOf(false) }
    var recenter by remember { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var step by rememberSaveable { mutableStateOf(CompanyStep.None) }

    if (!isAllowed) {
        PermissionExplanation(sosButton, isDenied, onAllow, onSettings)
        return
    }

    val phase = state.phase(mode)
    val isRecording = phase is TrekPhase.Recording
    LaunchedEffect(isRecording) { if (isRecording) chosen = null }
    val points = state.current?.points
    val trail = remember(points) { points.orEmpty().map { MapPoint(it.latitude, it.longitude) } }
    val members = state.whereabouts.markers
    val markers = remember(members) { members.map { it.toMapMarker() } }
    val focus = state.focus?.let { MapPoint(it.latitude, it.longitude) }
    // It changes every second. As a state, only the card that shows it is drawn again.
    val whereabouts = rememberUpdatedState(state.whereabouts)

    val climb = rememberClimb(if (phase is TrekPhase.Recording && hasRoomForClimb()) points else null, background)

    MapAndPanel(
        map = {
            Box {
                TrackMap(
                    points = trail,
                    followPosition = true,
                    recenter = recenter,
                    markers = markers,
                    onMarker = { selected = it },
                    focus = focus,
                    modifier = Modifier.fillMaxSize(),
                )
                OnTheMap(
                    keys = {
                        MapButton(
                            DesignR.drawable.ic_my_location, stringResource(R.string.my_location),
                            onClick = {
                                onFollowPhone()
                                recenter++
                            },
                        )
                    },
                    card = { SelectedMarker(whereabouts, selected, onClose = { selected = null }) },
                    name = {
                        if (isRecording && state.company.isKnown) {
                            CompanyKey(
                                state.company, canChange = !state.isSosActive && state.company.squads.isNotEmpty(),
                                onChange = { step = CompanyStep.Change },
                            )
                        }
                    },
                )
            }
        },
        readout = if (phase is TrekPhase.Before) null else ({ PhaseReadout(phase) }),
        panel = { PhasePanel(phase, onMode = { chosen = it }, checkButton, climb) },
        actions = {
            PhaseActions(
                phase,
                onStart = {
                    if (mayStart()) {
                        // An unfinished trek goes on with the company it had, if it had one.
                        val old = state.company.chosen.takeIf { phase !is TrekPhase.Before }
                        if (old == null) step = CompanyStep.Start else onStart(mode, old)
                    }
                },
                onFinish = { confirmFinish = true }, onFinishInterrupted,
            )
        },
        corner = { sosButton(Modifier) },
    )

    CompanyQuestions(
        step, { step = it }, state, isContinuing = phase !is TrekPhase.Before, hasContact, sosButton,
        onStart = { onStart(mode, it) }, onCompany, onContact,
    )
    if (confirmFinish) {
        Question(
            title = stringResource(R.string.finish_question),
            text = stringResource(R.string.finish_text),
            confirm = stringResource(R.string.finish_trek),
            dismiss = stringResource(R.string.keep_recording),
            onConfirm = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onFinish()
            },
            onClose = { confirmFinish = false },
        )
    }
}

@Composable
private fun SelectedMarker(whereabouts: State<Whereabouts>, selected: Long?, onClose: () -> Unit) {
    val around = whereabouts.value
    around.markers.find { it.senderId == selected }?.let { MarkerCard(it, around, onClose) }
}

private fun Marker.toMapMarker() = MapMarker(
    senderId, name, latitude, longitude, bearing,
    when (look) {
        MarkerLook.Fresh -> MapMarkerLook.Fresh
        MarkerLook.Fading -> MapMarkerLook.Fading
        MarkerLook.Grey -> MapMarkerLook.Grey
        MarkerLook.Sos -> MapMarkerLook.Sos
    },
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
            isAllowed = true, isDenied = false, sosButton = {}, checkButton = { TrekCheckButton {} },
            onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _ -> }, onFinish = {},
            onFinishInterrupted = {}, onCompany = {}, hasContact = true, onContact = {},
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
