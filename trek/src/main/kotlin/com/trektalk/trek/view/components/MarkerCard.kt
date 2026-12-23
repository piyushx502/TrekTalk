package com.trektalk.trek.view.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BatteryLevel
import com.trektalk.design.components.IconAction
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.agoText
import com.trektalk.design.components.formatAway
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.trek.R

/** It covers no more of the map than it needs to. */
private val CardWidth = 340.dp

/** About the member whose marker was tapped. How far away they are is the largest, because it says where to go. */
@Composable
fun MarkerCard(marker: Marker, whereabouts: Whereabouts, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    Surface(
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(Line.strong, MaterialTheme.colorScheme.onSurface),
        modifier = modifier.widthIn(max = CardWidth).fillMaxWidth(),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = Space.l, bottom = Space.m)) {
            Row {
                Text(
                    marker.name,
                    // Only the name is announced. How long ago it was changes all the time.
                    Modifier.weight(1f).padding(top = Space.m).semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                    style = type.titleLarge,
                )
                IconAction(DesignR.drawable.ic_close, stringResource(DesignR.string.close), onClose)
            }
            whereabouts.position?.let {
                val away = formatAway(metersBetween(it.latitude, it.longitude, marker.latitude, marker.longitude))
                Text(
                    largeFigure(stringResource(DesignR.string.away_from_you, away), away, type.displaySmall),
                    style = type.bodyLarge,
                )
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(end = Space.l), Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.seen_ago, agoText(whereabouts.now - marker.time)),
                    Modifier.padding(end = Space.l), style = type.bodyLarge,
                )
                marker.batteryPercent?.let { BatteryLevel(it) }
            }
        }
    }
}

@ScreenPreviews
@Composable
private fun MarkerCardPreview() = TrekTalkTheme {
    MarkerCard(
        Marker(1, "Meera", 30.1, 79.2, null, 64, 0, MarkerLook.Fresh), Whereabouts(now = 340), onClose = {},
    )
}
