package com.trektalk.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Icon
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
import com.trektalk.app.R
import com.trektalk.app.data.TrackingMode
import com.trektalk.app.squad.Marker
import com.trektalk.app.tracking.TrackingService
import com.trektalk.app.tracking.formatAway
import com.trektalk.app.tracking.metersBetween
import kotlinx.coroutines.delay

@Composable
fun TrekScreen(
    viewModel: TrekViewModel, sosViewModel: SosViewModel, onSosTooShort: () -> Unit, onOfflineMaps: () -> Unit, onCheck: () -> Unit,
) {
    val context = LocalContext.current
    val unfinished by viewModel.unfinished.collectAsStateWithLifecycle()
    val running by TrackingService.running.collectAsStateWithLifecycle()
    val gpsOn by TrackingService.gpsOn.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(TrackingMode.Endurance) }
    var recenter by remember { mutableIntStateOf(0) }
    var allowed by remember { mutableStateOf(context.hasPreciseLocation()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var locationOff by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    val markers by sosViewModel.markers.collectAsStateWithLifecycle()
    val focus by sosViewModel.focus.collectAsStateWithLifecycle()
    val ownSos by sosViewModel.own.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }

    // The permission can also be changed in Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = context.hasPreciseLocation() }

    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        allowed = context.hasPreciseLocation()
        denied = !allowed
    }

    if (!allowed) {
        PermissionExplanation(
            sosButton = { SosButton(sosViewModel, onSosTooShort) },
            denied = denied,
            onAllow = { permissionRequest.launch(requiredPermissions()) },
            onSettings = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
        )
        return
    }

    val current = unfinished
    fun start() {
        if (context.getSystemService(LocationManager::class.java).isLocationEnabled) {
            TrackingService.start(context, current?.trek?.mode ?: mode)
        } else {
            locationOff = true
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            TrackMap(
                points = current?.points.orEmpty(),
                followPosition = true,
                recenter = recenter,
                members = markers,
                onMember = { selected = it },
                focus = focus,
                modifier = Modifier.fillMaxSize(),
            )
            Column(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                SmallFloatingActionButton(onClick = onOfflineMaps) {
                    Icon(painterResource(R.drawable.ic_offline_map), stringResource(R.string.offline_maps))
                }
                SmallFloatingActionButton(onClick = { sosViewModel.focus.value = null; recenter++ }) {
                    Icon(painterResource(R.drawable.ic_my_location), stringResource(R.string.my_location))
                }
            }
            SosButton(sosViewModel, onSosTooShort, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 28.dp))
            markers.find { it.senderId == selected }?.let {
                MemberCard(it, sosViewModel, onClose = { selected = null }, Modifier.align(Alignment.TopCenter))
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                current != null && running -> {
                    val message = when {
                        !gpsOn -> R.string.gps_off
                        current.points.isEmpty() -> R.string.waiting_for_gps
                        else -> R.string.recording
                    }
                    Text(
                        stringResource(message),
                        color = if (gpsOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                    StatsRow(current.stats, elapsedSince(current.trek.startedAt))
                    if (ownSos != null) Text(stringResource(R.string.finish_after_sos), style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = { confirmFinish = true }, enabled = ownSos == null, modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.finish_trek))
                    }
                }

                current != null -> {
                    Text(stringResource(R.string.interrupted_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.interrupted_text))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = viewModel::finishInterrupted, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.finish_trek))
                        }
                        Button(onClick = ::start, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.continue_trek))
                        }
                    }
                }

                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == TrackingMode.Endurance,
                            onClick = { mode = TrackingMode.Endurance },
                            label = { Text(stringResource(R.string.endurance)) },
                        )
                        FilterChip(
                            selected = mode == TrackingMode.Performance,
                            onClick = { mode = TrackingMode.Performance },
                            label = { Text(stringResource(R.string.performance)) },
                        )
                    }
                    Text(
                        stringResource(
                            if (mode == TrackingMode.Endurance) R.string.endurance_text else R.string.performance_text,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TrekCheckButton(onCheck)
                    Button(onClick = ::start, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.start_trek))
                    }
                }
            }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(stringResource(R.string.finish_question)) },
            text = { Text(stringResource(R.string.finish_text)) },
            confirmButton = {
                TextButton(onClick = { confirmFinish = false; TrackingService.finish(context) }) {
                    Text(stringResource(R.string.finish_trek))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text(stringResource(R.string.keep_recording)) }
            },
        )
    }
    if (locationOff) {
        AlertDialog(
            onDismissRequest = { locationOff = false },
            title = { Text(stringResource(R.string.location_off_title)) },
            text = { Text(stringResource(R.string.location_off_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        locationOff = false
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    },
                ) { Text(stringResource(R.string.open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { locationOff = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun MemberCard(marker: Marker, viewModel: SosViewModel, onClose: () -> Unit, modifier: Modifier) {
    val now by viewModel.now.collectAsStateWithLifecycle()
    val position by viewModel.position.collectAsStateWithLifecycle()
    Card(modifier.padding(12.dp).fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(marker.name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.seen_ago, agoText(now - marker.time)))
                position?.let {
                    val meters = metersBetween(it.latitude, it.longitude, marker.latitude, marker.longitude)
                    Text(stringResource(R.string.away_from_you, formatAway(meters)))
                }
                marker.batteryPercent?.let { Text(stringResource(R.string.battery, it)) }
            }
            TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
        }
    }
}

@Composable
private fun PermissionExplanation(
    sosButton: @Composable () -> Unit, denied: Boolean, onAllow: () -> Unit, onSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.permission_location))
        Text(stringResource(R.string.permission_notification))
        if (denied) Text(stringResource(R.string.permission_denied), color = MaterialTheme.colorScheme.error)
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.allow)) }
        if (denied) {
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.open_settings))
            }
        }
        sosButton()
    }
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

fun Context.hasPreciseLocation() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()
