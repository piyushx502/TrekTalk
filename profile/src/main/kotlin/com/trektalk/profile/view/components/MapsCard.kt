package com.trektalk.profile.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.profile.R
import com.trektalk.shared.domain.maps.*
import com.trektalk.shared.presentation.maps.OfflineMapsState
import kotlin.math.round
import kotlin.math.roundToInt

/** What is worth saying first. A complete area is left out, because nothing has to be said about it. */
private val order = listOf(AreaState.Downloading, AreaState.WaitingForSignal, AreaState.TooLarge, AreaState.Paused)

/** The one area that the card tells about, or null if all are complete. */
internal fun unfinished(areas: List<Area>): Area? =
    areas.filter { it.state in order }.minByOrNull { order.indexOf(it.state) }

/** A larger picture would only cost memory. */
private const val MOST_SIDE = 480

/** The card shows a low strip of the map. */
private const val STRIP = 124

/** So many degrees to each side of the own place are shown. */
private const val AROUND_PLACE = 0.03

/** The place is rounded to about a kilometre. Otherwise a new map would be drawn for every step of a trek. */
private fun rounded(degrees: Double): Double = round(degrees * 100) / 100

/** The newest area, or else where the phone is. Null if neither is known. */
internal fun mapsSquare(areas: List<Area>?, position: Place?, width: Int): MapSquare? {
    val side = minOf(width, MOST_SIDE)
    if (side <= 0) return null
    val high = minOf(side, STRIP)
    val newest = areas.orEmpty().filter { it.bounds != null }.maxByOrNull { it.id }
    val bounds = newest?.bounds ?: position?.let(::boundsAround) ?: return null
    return squareAround(bounds.south, bounds.west, bounds.north, bounds.east, side).copy(high = high)
}

private fun boundsAround(place: Place): Bounds {
    val latitude = rounded(place.latitude)
    val longitude = rounded(place.longitude)
    return Bounds(
        latitude - AROUND_PLACE, longitude - AROUND_PLACE, latitude + AROUND_PLACE, longitude + AROUND_PLACE,
    )
}

/** How many areas there are and how large they are. Null while that is not known. */
@Composable
private fun amountText(areas: List<Area>?): String? = when {
    areas == null -> null

    areas.isEmpty() -> stringResource(R.string.profile_no_areas)

    else -> stringResource(
        R.string.profile_areas_and_size, pluralStringResource(R.plurals.profile_areas, areas.size, areas.size),
        formatMegabytes(areas.sumOf { it.bytes }),
    )
}

/** How [area] stands. If it is null, nothing is unfinished. */
@Composable
private fun areaText(area: Area?, hasAreas: Boolean): String {
    if (area == null) {
        return stringResource(if (hasAreas) R.string.profile_areas_ready else R.string.profile_without_signal)
    }
    return when (area.state) {
        AreaState.Downloading -> stringResource(R.string.profile_area_downloading, area.name, area.percent)
        AreaState.WaitingForSignal -> stringResource(R.string.profile_area_waiting, area.name)
        AreaState.TooLarge -> stringResource(R.string.profile_area_too_large, area.name)
        else -> stringResource(R.string.profile_area_paused, area.name)
    }
}

/** The offline maps in short. Screen readers get all of it together. */
@Composable
internal fun MapsCard(maps: OfflineMapsState) {
    val areas = maps.areas
    val area = areas?.let(::unfinished)
    val title = stringResource(DesignR.string.offline_maps)
    val figure = amountText(areas)
    val line = areaText(area, hasAreas = !areas.isNullOrEmpty())
    val spoken = listOfNotNull(title, figure, line).joinToString(". ")
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        MapStrip(maps)
        Row(
            Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.s, top = Space.m, bottom = Space.xs),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                CardHead(title, figure = figure)
                val below = Modifier.padding(start = Space.xs, end = Space.xs, top = 3.dp)
                if (area?.state == AreaState.TooLarge) {
                    ProblemLine(line, below)
                } else {
                    QuietText(line, below)
                }
                if (area?.state == AreaState.Downloading) {
                    PillBar(area.percent / 100f, Modifier.padding(start = Space.xs, end = Space.xs, top = 10.dp))
                }
            }
            Chevron(20.dp, LocalPageColors.current.quiet)
        }
    }
}

/** A strip of the map. Without signal and without an area it stays plain. */
@Composable
private fun MapStrip(maps: OfflineMapsState) = BoxWithConstraints(
    Modifier.fillMaxWidth().height(STRIP.dp).clip(RoundedCornerShape(20.dp)).background(LocalPageColors.current.tile),
) {
    val picture = mapPicture(mapsSquare(maps.areas, maps.position, maxWidth.value.roundToInt()))
    // A picture that was already there does not fade in again.
    val shown = animateFloatAsState(if (picture == null) 0f else 1f, Flow.open(), label = "picture")
    if (picture != null) {
        Image(
            picture, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value },
            contentScale = ContentScale.Crop,
        )
    }
}
