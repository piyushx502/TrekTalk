package com.trektalk.app.ui

import android.app.Application
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.trektalk.app.R
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.map.Area
import com.trektalk.app.map.AreaState
import com.trektalk.app.map.Bounds
import com.trektalk.app.map.MAX_AREA_BYTES
import com.trektalk.app.map.MAX_AREA_TILES
import com.trektalk.app.map.expectedBytes
import com.trektalk.app.map.tileCount
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.maplibre.android.maps.MapLibreMap

/** Letters, symbols and the shaded relief, which every download also needs. Measured on 2026-12-23. */
private const val EXTRA_BYTES = 8_500_000L

sealed interface SizeCheck {
    data object Checking : SizeCheck
    data class Ready(val bounds: Bounds, val bytes: Long, val onMobileData: Boolean) : SizeCheck
    data object TooLarge : SizeCheck
    data object NoStorage : SizeCheck
    data object NoConnection : SizeCheck
}

class OfflineMapViewModel(application: Application) : AndroidViewModel(application) {
    private val maps = (application as TrekTalkApplication).offlineMaps
    private var checking: Job? = null
    val areas = maps.areas
    val check = MutableStateFlow<SizeCheck?>(null)

    fun check(bounds: Bounds) {
        checking?.cancel()
        check.value = SizeCheck.Checking
        checking = viewModelScope.launch {
            check.value = try {
                val bytes = maps.expectedBytes(bounds) + EXTRA_BYTES
                when {
                    bytes > MAX_AREA_BYTES -> SizeCheck.TooLarge
                    // Twice the size, because the estimate can be wrong and the phone needs room for the trek too.
                    maps.freeBytes() < 2 * bytes -> SizeCheck.NoStorage
                    else -> SizeCheck.Ready(bounds, bytes, maps.isOnMobileData())
                }
            } catch (e: IOException) {
                Log.w("OfflineMap", "Could not check the size", e)
                SizeCheck.NoConnection
            }
        }
    }

    fun cancelCheck() {
        checking?.cancel()
        check.value = null
    }

    fun download(name: String, bounds: Bounds, onError: () -> Unit) {
        check.value = null
        maps.download(name, bounds, onError)
    }

    fun resume(area: Area) = maps.resume(area.id)
    fun delete(area: Area) = maps.delete(area.id)
}

@Composable
fun OfflineMapsScreen(viewModel: OfflineMapViewModel, onAdd: () -> Unit) {
    val areas by viewModel.areas.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<Area?>(null) }
    Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
        Text(
            stringResource(R.string.offline_maps), style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyColumn(Modifier.weight(1f)) {
            if (areas?.isEmpty() == true) item { Text(stringResource(R.string.no_areas), Modifier.padding(16.dp)) }
            items(areas.orEmpty(), key = { it.id }) { area ->
                AreaRow(area, onResume = { viewModel.resume(area) }, onDelete = { deleting = area })
                HorizontalDivider()
            }
        }
        Text(
            stringResource(R.string.map_credits), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(16.dp),
        )
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.add_area))
        }
    }
    deleting?.let { area ->
        val isComplete = area.state == AreaState.Complete
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(if (isComplete) R.string.delete_area else R.string.cancel_area, area.name)) },
            text = { Text(stringResource(R.string.delete_area_text)) },
            confirmButton = {
                TextButton(onClick = { deleting = null; viewModel.delete(area) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.keep)) } },
        )
    }
}

@Composable
private fun AreaRow(area: Area, onResume: () -> Unit, onDelete: () -> Unit) {
    val isRunning = area.state == AreaState.Downloading || area.state == AreaState.WaitingForSignal
    ListItem(
        headlineContent = { Text(area.name) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when (area.state) {
                        AreaState.Downloading -> stringResource(R.string.area_downloading, area.percent, megabytes(area.bytes))
                        AreaState.WaitingForSignal -> stringResource(R.string.area_waiting, area.percent)
                        AreaState.Paused -> stringResource(R.string.area_paused, area.percent)
                        AreaState.Complete -> stringResource(R.string.area_complete, megabytes(area.bytes))
                        AreaState.TooLarge -> stringResource(R.string.area_over_limit)
                    },
                )
                if (isRunning) LinearProgressIndicator(progress = { area.percent / 100f }, modifier = Modifier.fillMaxWidth())
                if (area.state == AreaState.Paused) {
                    TextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
                }
            }
        },
        trailingContent = {
            TextButton(onClick = onDelete) { Text(stringResource(if (isRunning) R.string.cancel else R.string.delete)) }
        },
    )
}

@Composable
fun NewAreaScreen(viewModel: OfflineMapViewModel, start: Place?, onDone: () -> Unit, onError: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    // Only the first one counts, or the map would jump away while an area is being chosen.
    var firstPlace by remember { mutableStateOf(start) }
    if (firstPlace == null) firstPlace = start
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var bounds by remember { mutableStateOf<Bounds?>(null) }
    val check by viewModel.check.collectAsStateWithLifecycle()
    val inset = with(LocalDensity.current) { FRAME_INSET.toPx() }

    DisposableEffect(map, size) {
        val readyMap = map
        val update = MapLibreMap.OnCameraIdleListener { bounds = readyMap?.frame(size, inset) }
        // The frame must not be tilted or turned, because an area is always a straight rectangle.
        readyMap?.uiSettings?.isRotateGesturesEnabled = false
        readyMap?.uiSettings?.isTiltGesturesEnabled = false
        readyMap?.addOnCameraIdleListener(update)
        update.onCameraIdle()
        onDispose { readyMap?.removeOnCameraIdleListener(update) }
    }
    // The keyboard closes first. The frame then grows, and what is measured must be what is seen and downloaded.
    val focusManager = LocalFocusManager.current
    var wantsCheck by remember { mutableStateOf(false) }
    LaunchedEffect(wantsCheck) {
        if (!wantsCheck) return@LaunchedEffect
        delay(600)
        bounds?.let(viewModel::check)
        wantsCheck = false
    }
    DisposableEffect(viewModel) { onDispose { viewModel.cancelCheck() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).onSizeChanged { size = it }) {
            TrackMap(
                points = emptyList(), followPosition = false, focus = firstPlace, focusZoom = 11.0, onReady = { map = it },
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().padding(FRAME_INSET).border(3.dp, MaterialTheme.colorScheme.primary))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val fits = (bounds?.tileCount() ?: Long.MAX_VALUE) <= MAX_AREA_TILES
            Text(
                stringResource(if (fits) R.string.area_fits else R.string.area_too_large),
                color = if (fits) Color.Unspecified else MaterialTheme.colorScheme.error,
            )
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.area_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { focusManager.clearFocus(); wantsCheck = true },
                enabled = fits && name.isNotBlank() && check == null && !wantsCheck,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.check_size)) }
        }
    }

    val result = check ?: return
    val ready = result as? SizeCheck.Ready
    AlertDialog(
        onDismissRequest = viewModel::cancelCheck,
        title = ready?.let { { Text(stringResource(R.string.download_question, name.trim())) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.Start) {
                when (result) {
                    SizeCheck.Checking -> {
                        Text(stringResource(R.string.checking_size))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    is SizeCheck.Ready -> {
                        Text(stringResource(R.string.expected_size, megabytes(result.bytes)))
                        if (result.onMobileData) {
                            Text(stringResource(R.string.on_mobile_data), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    SizeCheck.TooLarge -> Text(stringResource(R.string.area_over_limit))
                    SizeCheck.NoStorage -> Text(stringResource(R.string.no_storage))
                    SizeCheck.NoConnection -> Text(stringResource(R.string.area_no_connection))
                }
            }
        },
        confirmButton = {
            if (ready != null) {
                TextButton(
                    onClick = {
                        viewModel.download(name.trim(), ready.bounds, onError)
                        onDone()
                    },
                ) { Text(stringResource(R.string.download)) }
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::cancelCheck) {
                Text(stringResource(if (ready != null || result == SizeCheck.Checking) R.string.cancel else R.string.ok), textAlign = TextAlign.End)
            }
        },
    )
}

private val FRAME_INSET = 24.dp

private fun MapLibreMap.frame(size: IntSize, inset: Float): Bounds? {
    if (size.width <= 2 * inset || size.height <= 2 * inset) return null
    val topLeft = projection.fromScreenLocation(android.graphics.PointF(inset, inset))
    val bottomRight = projection.fromScreenLocation(android.graphics.PointF(size.width - inset, size.height - inset))
    if (bottomRight.longitude <= topLeft.longitude || topLeft.latitude <= bottomRight.latitude) return null
    return Bounds(bottomRight.latitude, topLeft.longitude, topLeft.latitude, bottomRight.longitude)
}

private fun megabytes(bytes: Long) = String.format(Locale.getDefault(), "%.0f MB", (bytes / 1e6).coerceAtLeast(1.0))
