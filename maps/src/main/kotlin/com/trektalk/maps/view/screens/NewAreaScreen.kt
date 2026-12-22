package com.trektalk.maps.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.FramedMap
import com.trektalk.design.components.MapPoint
import com.trektalk.maps.R
import com.trektalk.maps.view.components.SizeCheckDialog
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.MAX_AREA_TILES
import com.trektalk.shared.domain.maps.tileCount
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import kotlinx.coroutines.delay

@Composable
internal fun NewAreaRoute(viewModel: OfflineMapsViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) { onDispose { viewModel.cancelCheck() } }
    NewAreaScreen(
        state,
        onCheck = viewModel::check,
        onCancelCheck = viewModel::cancelCheck,
        onDownload = { name, bounds ->
            viewModel.download(name, bounds)
            onDone()
        },
    )
}

@Composable
internal fun NewAreaScreen(
    state: OfflineMapsState,
    onCheck: (Bounds) -> Unit,
    onCancelCheck: () -> Unit,
    onDownload: (name: String, bounds: Bounds) -> Unit,
) {
    val check = state.check
    var name by rememberSaveable { mutableStateOf("") }
    var bounds by remember { mutableStateOf<Bounds?>(null) }

    // The keyboard closes first. The frame then grows, and what is measured must be what is seen and downloaded.
    val focusManager = LocalFocusManager.current
    var wantsCheck by remember { mutableStateOf(false) }
    LaunchedEffect(wantsCheck) {
        if (!wantsCheck) return@LaunchedEffect
        delay(600)
        bounds?.let(onCheck)
        wantsCheck = false
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        FramedMap(
            start = state.position?.let { MapPoint(it.latitude, it.longitude) },
            onBounds = { frame -> bounds = frame?.run { Bounds(south, west, north, east) } },
            modifier = Modifier.weight(1f),
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val fits = (bounds?.tileCount() ?: Long.MAX_VALUE) <= MAX_AREA_TILES
            Text(
                stringResource(if (fits) R.string.area_fits else R.string.area_too_large),
                color = if (fits) Color.Unspecified else MaterialTheme.colorScheme.error,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.area_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    focusManager.clearFocus()
                    wantsCheck = true
                },
                enabled = fits && name.isNotBlank() && check == null && !wantsCheck,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.check_size)) }
        }
    }

    if (check != null) {
        SizeCheckDialog(
            name.trim(), check, onDownload = { onDownload(name.trim(), it) }, onCancel = onCancelCheck,
        )
    }
}
