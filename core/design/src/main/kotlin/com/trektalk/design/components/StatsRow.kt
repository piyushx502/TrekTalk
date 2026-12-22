package com.trektalk.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R

@Composable
fun StatsRow(distanceMeters: Double, elevationGainMeters: Double, millis: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Stat(R.string.distance, formatDistance(distanceMeters))
            Stat(R.string.time, formatDuration(millis))
        }
        Row {
            Stat(R.string.pace, formatPace(distanceMeters, millis))
            Stat(R.string.elevation_gain, formatElevation(elevationGainMeters))
        }
    }
}

@Composable
private fun RowScope.Stat(label: Int, value: String) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}
