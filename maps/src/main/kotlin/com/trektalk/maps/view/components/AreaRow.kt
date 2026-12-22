package com.trektalk.maps.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.maps.R
import com.trektalk.maps.view.util.megabytes
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

@Composable
internal fun AreaRow(area: Area, onResume: () -> Unit, onDelete: () -> Unit) {
    val isRunning = area.state == AreaState.Downloading || area.state == AreaState.WaitingForSignal
    ListItem(
        headlineContent = { Text(area.name) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when (area.state) {
                        AreaState.Downloading ->
                            stringResource(R.string.area_downloading, area.percent, megabytes(area.bytes))
                        AreaState.WaitingForSignal -> stringResource(R.string.area_waiting, area.percent)
                        AreaState.Paused -> stringResource(R.string.area_paused, area.percent)
                        AreaState.Complete -> stringResource(R.string.area_complete, megabytes(area.bytes))
                        AreaState.TooLarge -> stringResource(R.string.area_over_limit)
                    },
                )
                if (isRunning) {
                    LinearProgressIndicator(progress = { area.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                if (area.state == AreaState.Paused) {
                    TextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
                }
            }
        },
        trailingContent = {
            TextButton(onClick = onDelete) {
                Text(stringResource(if (isRunning) DesignR.string.cancel else R.string.delete))
            }
        },
    )
}
