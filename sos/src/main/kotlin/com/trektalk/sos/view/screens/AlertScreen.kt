package com.trektalk.sos.view.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.agoText
import com.trektalk.design.components.formatAway
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.R
import com.trektalk.sos.view.components.FullScreen
import com.trektalk.sos.view.components.RedOutlinedButton
import com.trektalk.sos.view.components.WhiteButton
import com.trektalk.sos.view.util.clockTime
import com.trektalk.sos.view.util.coordinates
import com.trektalk.sos.view.util.openDialler

/** The SOS of somebody else. It cannot be closed before it was seen. */
@Composable
internal fun AlertScreen(
    state: SosState,
    alert: SosAlert,
    onSeen: () -> Unit,
    onHide: () -> Unit,
    onShowMap: (Place) -> Unit,
) {
    val context = LocalContext.current
    val (now, position, markers) = state.whereabouts
    val name = alert.name ?: stringResource(DesignR.string.someone)
    // Newer than the SOS itself if the person is also recording a trek.
    val marker = markers.find { it.senderId == alert.senderId }
    val latitude = marker?.latitude ?: alert.latitude
    val longitude = marker?.longitude ?: alert.longitude
    val isOver = alert.endedAt != null
    FullScreen(onDismiss = { if (alert.seen || isOver) onHide() }) {
        Text(
            stringResource(
                when {
                    isOver -> R.string.is_safe
                    state.isOld(alert) -> R.string.old_sos
                    else -> DesignR.string.needs_help
                },
                name,
            ),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.sos_time, context.clockTime(alert.time), agoText(now - alert.time)))
        if (latitude != null && longitude != null) {
            val time = marker?.time ?: alert.positionTime ?: alert.time
            position?.let {
                val meters = metersBetween(it.latitude, it.longitude, latitude, longitude)
                Text(
                    stringResource(DesignR.string.away_from_you, formatAway(meters)),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Text(stringResource(R.string.their_position, coordinates(latitude, longitude), agoText(now - time)))
        } else {
            Text(stringResource(R.string.no_position_known))
        }
        (marker?.batteryPercent ?: alert.batteryPercent)?.let {
            Text(stringResource(DesignR.string.battery, it))
        }

        if (!alert.seen && !isOver) {
            WhiteButton(onClick = onSeen, Modifier.heightIn(min = 112.dp)) {
                Text(stringResource(R.string.i_have_seen_this), style = MaterialTheme.typography.headlineSmall)
            }
        } else {
            if (latitude != null && longitude != null) {
                WhiteButton(onClick = { onShowMap(Place(latitude, longitude)) }) {
                    Text(stringResource(R.string.show_on_map))
                }
            }
            RedOutlinedButton(onClick = onHide, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.back_to_app))
            }
        }
        WhiteButton(onClick = context::openDialler) { Text(stringResource(R.string.call_112)) }
    }
}
