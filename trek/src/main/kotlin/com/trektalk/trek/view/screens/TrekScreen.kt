package com.trektalk.trek.view.screens

import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MapMarker
import com.trektalk.design.components.MapMarkerLook
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.StatsRow
import com.trektalk.design.components.TrackMap
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.components.openAppSettings
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.trek.R
import com.trektalk.trek.view.components.MarkerCard
import com.trektalk.trek.view.components.PermissionExplanation
import com.trektalk.trek.view.components.TrekCheckButton
import kotlinx.coroutines.delay

@Composable
fun TrekRoute(
    viewModel: TrekViewModel, sosButton: @Composable (Modifier) -> Unit, onOfflineMaps: () -> Unit, onCheck: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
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
        onOfflineMaps = onOfflineMaps,
        onFollowPhone = viewModel::followPhone,
        onStart = { mode ->
            if (context.getSystemService(LocationManager::class.java).isLocationEnabled) {
                viewModel.start(mode)
            } else {
                locationOff = true
            }
        },
        onFinish = viewModel::finish,
        onFinishInterrupted = viewModel::finishInterrupted,
    )
    if (allowed && locationOff) {
        LocationOffDialog(
            onSettings = {
                locationOff = false
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            },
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
    onOfflineMaps: () -> Unit,
    onFollowPhone: () -> Unit,
    onStart: (TrackingMode) -> Unit,
    onFinish: () -> Unit,
    onFinishInterrupted: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(TrackingMode.Endurance) }
    var confirmFinish by remember { mutableStateOf(false) }
    var recenter by remember { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }

    if (!isAllowed) {
        PermissionExplanation(sosButton, isDenied, onAllow, onSettings)
        return
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            SquadTrackMap(state, recenter, onMarker = { selected = it }, Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                SmallFloatingActionButton(onClick = onOfflineMaps) {
                    Icon(painterResource(R.drawable.ic_offline_map), stringResource(DesignR.string.offline_maps))
                }
                SmallFloatingActionButton(onClick = {
                    onFollowPhone()
                    recenter++
                }) {
                    Icon(painterResource(R.drawable.ic_my_location), stringResource(R.string.my_location))
                }
            }
            sosButton(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 28.dp))
            state.whereabouts.markers.find { it.senderId == selected }?.let {
                MarkerCard(it, state.whereabouts, onClose = { selected = null }, Modifier.align(Alignment.TopCenter))
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val current = state.current
            when {
                current != null && state.isRecording -> Recording(state, current, onFinish = { confirmFinish = true })
                current != null -> Interrupted(onFinishInterrupted, onContinue = { onStart(mode) })
                else -> NewTrek(mode, onMode = { mode = it }, checkButton, onStart = { onStart(mode) })
            }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(stringResource(R.string.finish_question)) },
            text = { Text(stringResource(R.string.finish_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    onFinish()
                }) {
                    Text(stringResource(R.string.finish_trek))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text(stringResource(R.string.keep_recording)) }
            },
        )
    }
}

@Composable
private fun SquadTrackMap(state: TrekState, recenter: Int, onMarker: (Long?) -> Unit, modifier: Modifier) {
    val points = state.current?.points
    val markers = state.whereabouts.markers
    TrackMap(
        points = remember(points) { points.orEmpty().map { MapPoint(it.latitude, it.longitude) } },
        followPosition = true,
        recenter = recenter,
        markers = remember(markers) { markers.map { it.toMapMarker() } },
        onMarker = onMarker,
        focus = state.focus?.let { MapPoint(it.latitude, it.longitude) },
        modifier = modifier,
    )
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

@Composable
private fun Recording(state: TrekState, current: TrekView, onFinish: () -> Unit) {
    val message = when {
        !state.isGpsOn -> R.string.gps_off
        current.points.isEmpty() -> R.string.waiting_for_gps
        else -> R.string.recording
    }
    Text(
        stringResource(message),
        color = if (state.isGpsOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
    )
    StatsRow(current.stats.distanceMeters, current.stats.elevationGainMeters, elapsedSince(current.trek.startedAt))
    if (state.isSosActive) {
        Text(stringResource(R.string.finish_after_sos), style = MaterialTheme.typography.bodySmall)
    }
    Button(onClick = onFinish, enabled = !state.isSosActive, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.finish_trek))
    }
}

@Composable
private fun Interrupted(onFinish: () -> Unit, onContinue: () -> Unit) {
    Text(stringResource(DesignR.string.interrupted_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.interrupted_text))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onFinish, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.finish_trek))
        }
        Button(onClick = onContinue, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.continue_trek))
        }
    }
}

@Composable
private fun NewTrek(
    mode: TrackingMode, onMode: (TrackingMode) -> Unit, checkButton: @Composable () -> Unit, onStart: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = mode == TrackingMode.Endurance,
            onClick = { onMode(TrackingMode.Endurance) },
            label = { Text(stringResource(R.string.endurance)) },
        )
        FilterChip(
            selected = mode == TrackingMode.Performance,
            onClick = { onMode(TrackingMode.Performance) },
            label = { Text(stringResource(R.string.performance)) },
        )
    }
    Text(
        stringResource(if (mode == TrackingMode.Endurance) R.string.endurance_text else R.string.performance_text),
        style = MaterialTheme.typography.bodySmall,
    )
    checkButton()
    Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.start_trek))
    }
}

@Composable
private fun LocationOffDialog(onSettings: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.location_off_title)) },
        text = { Text(stringResource(R.string.location_off_text)) },
        confirmButton = { TextButton(onClick = onSettings) { Text(stringResource(DesignR.string.open_settings)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(DesignR.string.cancel)) } },
    )
}

@Composable
private fun elapsedSince(startedAt: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return now - startedAt
}

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()
