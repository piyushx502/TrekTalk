package com.trektalk.history.view.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.StatsRow
import com.trektalk.design.components.TrackMap
import com.trektalk.history.R
import com.trektalk.history.view.components.startText
import com.trektalk.shared.presentation.history.TrekDetailsEffect
import com.trektalk.shared.presentation.history.TrekDetailsState
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun TrekDetailsRoute(
    trekId: Long,
    viewModel: TrekDetailsViewModel = koinViewModel {
        parametersOf(trekId)
    },
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is TrekDetailsEffect.Share -> context.shareGpx(effect.name, effect.gpx)
            }
        }
    }
    TrekDetailsScreen(state, onExport = viewModel::export)
}

@Composable
fun TrekDetailsScreen(state: TrekDetailsState, onExport: () -> Unit) {
    val (trek, points, stats) = state.view ?: return
    val route = remember(points) { points.map { MapPoint(it.latitude, it.longitude) } }
    Column(Modifier.fillMaxSize()) {
        TrackMap(route, followPosition = false, modifier = Modifier.weight(1f).fillMaxWidth())
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(trek.startText(), style = MaterialTheme.typography.titleMedium)
            StatsRow(stats.distanceMeters, stats.elevationGainMeters, trek.durationMillis)
            if (points.isNotEmpty()) {
                OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.export_gpx))
                }
            }
        }
    }
}

private suspend fun Context.shareGpx(name: String, text: String) {
    val file = withContext(Dispatchers.IO) {
        val folder = File(cacheDir, "gpx")
        folder.deleteRecursively() // Earlier exports are not needed any more.
        folder.mkdirs()
        File(folder, "$name.gpx").apply { writeText(text) }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/gpx+xml")
        .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}
