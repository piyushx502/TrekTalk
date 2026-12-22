package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.agoText
import com.trektalk.design.components.formatAway
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.trek.R

/** About the member whose marker was tapped. */
@Composable
fun MarkerCard(marker: Marker, whereabouts: Whereabouts, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier.padding(12.dp).fillMaxWidth()) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(marker.name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.seen_ago, agoText(whereabouts.now - marker.time)))
                whereabouts.position?.let {
                    val meters = metersBetween(it.latitude, it.longitude, marker.latitude, marker.longitude)
                    Text(stringResource(DesignR.string.away_from_you, formatAway(meters)))
                }
                marker.batteryPercent?.let { Text(stringResource(DesignR.string.battery, it)) }
            }
            TextButton(onClick = onClose) { Text(stringResource(DesignR.string.close)) }
        }
    }
}
