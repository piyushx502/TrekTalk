package com.trektalk.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.app.R
import com.trektalk.app.data.Trek
import com.trektalk.app.tracking.TrackStats
import com.trektalk.app.tracking.formatDistance
import com.trektalk.app.tracking.formatDuration
import com.trektalk.app.tracking.formatElevation
import com.trektalk.app.tracking.formatPace
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(viewModel: TrekViewModel, onOpen: (Long) -> Unit) {
    val treks = viewModel.history.collectAsStateWithLifecycle().value ?: return
    if (treks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.history_empty), textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(treks, key = { it.id }) { trek ->
            ListItem(
                headlineContent = { Text(trek.startText()) },
                supportingContent = { Text(formatDuration(trek.durationMillis())) },
                modifier = Modifier.clickable { onOpen(trek.id) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
fun TrekDetailsScreen(viewModel: TrekViewModel, trekId: Long) {
    val view by remember(trekId) { viewModel.trek(trekId) }.collectAsStateWithLifecycle(null)
    val shown = view ?: return
    Column(Modifier.fillMaxSize()) {
        TrackMap(shown.points, followPosition = false, modifier = Modifier.weight(1f).fillMaxWidth())
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(shown.trek.startText(), style = MaterialTheme.typography.titleMedium)
            StatsRow(shown.stats, shown.trek.durationMillis())
        }
    }
}

@Composable
fun StatsRow(stats: TrackStats, millis: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Stat(R.string.distance, formatDistance(stats.distanceMeters), Modifier.weight(1f))
            Stat(R.string.time, formatDuration(millis), Modifier.weight(1f))
        }
        Row {
            Stat(R.string.pace, formatPace(stats.distanceMeters, millis), Modifier.weight(1f))
            Stat(R.string.elevation_gain, formatElevation(stats.elevationGainMeters), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: Int, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

private fun Trek.startText(): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(startedAt))

private fun Trek.durationMillis(): Long = (endedAt ?: startedAt) - startedAt
