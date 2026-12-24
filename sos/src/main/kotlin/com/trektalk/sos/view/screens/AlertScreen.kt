package com.trektalk.sos.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.agoText
import com.trektalk.design.components.formatAway
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.SosEdge
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.R
import com.trektalk.sos.view.components.Fact
import com.trektalk.sos.view.components.FactRow
import com.trektalk.sos.view.components.FullScreen
import com.trektalk.sos.view.components.HugeButton
import com.trektalk.sos.view.components.LargeDial
import com.trektalk.sos.view.components.NameSentence
import com.trektalk.sos.view.components.NorthDial
import com.trektalk.sos.view.components.OLD_SECONDS
import com.trektalk.sos.view.components.PageParts
import com.trektalk.sos.view.components.PlaceFact
import com.trektalk.sos.view.components.RedLook
import com.trektalk.sos.view.components.Room
import com.trektalk.sos.view.components.SosKey
import com.trektalk.sos.view.components.SosPage
import com.trektalk.sos.view.components.beware
import com.trektalk.sos.view.components.largeDigits
import com.trektalk.sos.view.util.bearing
import com.trektalk.sos.view.util.clockTime
import com.trektalk.sos.view.util.coordinates
import com.trektalk.sos.view.util.directionText
import com.trektalk.sos.view.util.openDialler

/** The SOS of somebody else. It cannot be closed before it was seen. */
@Composable
internal fun AlertScreen(
    state: SosState,
    alert: SosAlert,
    onSeen: () -> Unit,
    onHide: () -> Unit,
    onShowMap: (Place) -> Unit,
) = FullScreen(
    title = alertTitle(state, alert),
    onDismiss = { if (alert.seen || alert.endedAt != null) onHide() },
    look = RedLook,
    parts = alertParts(state, alert, onSeen, onHide, onShowMap),
)

/** The same without a window of its own, for previews. */
@Composable
internal fun AlertPage(
    state: SosState,
    alert: SosAlert,
    onSeen: () -> Unit,
    onHide: () -> Unit,
    onShowMap: (Place) -> Unit,
) = SosPage(alertTitle(state, alert), RedLook, alertParts(state, alert, onSeen, onHide, onShowMap))

private fun alertParts(
    state: SosState, alert: SosAlert, onSeen: () -> Unit, onHide: () -> Unit, onShowMap: (Place) -> Unit,
) = PageParts(
    status = {
        Box(Modifier.padding(horizontal = Space.l).padding(top = Space.l, bottom = Space.xs)) {
            val name = alert.name ?: stringResource(DesignR.string.someone)
            NameSentence(alertTitle(state, alert), name, Modifier.semantics { heading() })
        }
    },
    facts = { AlertFacts(state, alert, it) },
    actions = { AlertActions(alert, lastPlace(state, alert), onSeen, onHide, onShowMap) },
    call = {
        val isMain = alert.seen && alert.endedAt == null && lastPlace(state, alert) == null
        // Always as high as this. If it grew, a second tap on "I have seen this" could open the dialler.
        SosKey(
            stringResource(R.string.call_112), LocalContext.current::openDialler, isMain = isMain,
            icon = DesignR.drawable.ic_call, height = CallHeight, style = MaterialTheme.typography.titleLarge,
        )
    },
)

private val CallHeight = 64.dp

@Composable
private fun alertTitle(state: SosState, alert: SosAlert): String = stringResource(
    when {
        alert.endedAt != null -> R.string.is_safe
        state.isOld(alert) -> R.string.old_sos
        else -> DesignR.string.needs_help
    },
    alert.name ?: stringResource(DesignR.string.someone),
)

/** Newer than the SOS itself if the person is also recording a trek. */
private fun newestMarker(state: SosState, alert: SosAlert) = state.whereabouts.markers.find {
    (alert.userId != null && it.userId == alert.userId) || it.senderId == alert.senderId
}

private fun lastPlace(state: SosState, alert: SosAlert): Place? {
    val marker = newestMarker(state, alert)
    val latitude = marker?.latitude ?: alert.latitude
    val longitude = marker?.longitude ?: alert.longitude
    return if (latitude != null && longitude != null) Place(latitude, longitude) else null
}

@Composable
private fun AlertFacts(state: SosState, alert: SosAlert, room: Room) {
    val now = state.whereabouts.now
    val marker = newestMarker(state, alert)
    val place = lastPlace(state, alert)
    val own = state.whereabouts.position
    val placeAge = now - (marker?.time ?: alert.positionTime ?: alert.time)
    if (place != null && own != null) {
        // Smaller when it is over, because nobody has to go there any more.
        val isLarge = room == Room.Tall && alert.endedAt == null
        Away(own, place, placeAge, ownAge = now - own.time / 1000, isLarge)
    } else if (place == null) {
        Text(stringResource(R.string.no_position_known), style = MaterialTheme.typography.titleLarge)
    }
    FactRow {
        val time = LocalContext.current.clockTime(alert.time)
        Fact(largeDigits(agoText(now - alert.time)), stringResource(R.string.last_message_label, time))
        (marker?.batteryPercent ?: alert.batteryPercent)?.let {
            Fact(AnnotatedString(stringResource(DesignR.string.percent, it)), stringResource(R.string.battery_label))
        }
    }
    if (place != null) {
        PlaceFact(coordinates(place.latitude, place.longitude), stringResource(R.string.position_label))
        // Otherwise it stands beside the direction.
        if (own == null) {
            Fact(
                largeDigits(agoText(placeAge)), stringResource(R.string.position_updated_label),
                isOld = placeAge >= OLD_SECONDS,
            )
        }
    }
}

/** From here on, the age of the own position is worth a line. */
private const val NOT_FRESH_SECONDS = 2 * 60L

/** How far away and in which direction. The age stands right beside it, because both are only as true as it is new. */
@Composable
private fun Away(own: TrackPoint, place: Place, placeAge: Long, ownAge: Long, isLarge: Boolean) {
    val from = Place(own.latitude, own.longitude)
    val meters = metersBetween(from.latitude, from.longitude, place.latitude, place.longitude)
    val bearing = bearing(from, place, own.accuracy)
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        when {
            bearing == null -> AwayText(meters, null, placeAge)
            isLarge -> Box(Modifier.fillMaxWidth(), Alignment.Center) {
                NorthDial(bearing, LargeDial) {
                    AwayText(meters, bearing, placeAge, Alignment.CenterHorizontally)
                }
            }
            // The words come first, because large text may leave room for only one of them.
            else -> FlowRow(
                Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.xl), Arrangement.spacedBy(Space.m),
                itemVerticalAlignment = Alignment.Bottom,
            ) {
                AwayText(meters, bearing, placeAge)
                NorthDial(bearing, SmallDial)
            }
        }
        if (ownAge >= NOT_FRESH_SECONDS) {
            Age(stringResource(R.string.own_position_from, agoText(ownAge)), ownAge >= OLD_SECONDS)
        }
    }
}

private val SmallDial = 120.dp

@Composable
private fun AwayText(
    meters: Double, bearing: Double?, age: Long, alignment: Alignment.Horizontal = Alignment.Start,
) = Column(Modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = alignment) {
    val type = MaterialTheme.typography
    if (bearing == null) {
        Text(stringResource(DesignR.string.away_from_you, formatAway(meters)), style = type.displayMedium)
    } else {
        Text(smallUnit(formatAway(meters)), style = type.displayLarge)
        Text(stringResource(directionText(bearing)), style = type.titleMedium)
    }
    Age(agoText(age), age >= OLD_SECONDS)
}

/** An old one is white with dark text, so that nobody follows it without thinking. */
@Composable
private fun Age(text: String, isOld: Boolean) {
    val type = MaterialTheme.typography
    if (isOld) {
        Text(text, Modifier.padding(top = Space.xs).beware(), SosEdge, style = type.titleMedium)
    } else {
        Text(text, style = type.bodyLarge)
    }
}

/** The keys above Call 112, which is always there and always last. */
@Composable
private fun AlertActions(
    alert: SosAlert, place: Place?, onSeen: () -> Unit, onHide: () -> Unit, onShowMap: (Place) -> Unit,
) {
    if (!alert.seen && alert.endedAt == null) {
        SosKey(
            stringResource(R.string.i_have_seen_this), onSeen, isMain = true, height = HugeButton,
            style = MaterialTheme.typography.headlineMedium,
        )
        return
    }
    // When it is over, nothing here is urgent any more.
    val isOver = alert.endedAt != null
    if (place != null) {
        SosKey(
            stringResource(R.string.show_on_map), { onShowMap(place) }, isMain = !isOver,
            icon = DesignR.drawable.ic_map, height = if (isOver) TouchSize.button else TouchSize.mainButton,
        )
    }
    SosKey(stringResource(R.string.back_to_app), onHide, isMain = isOver)
}
