package com.trektalk.profile.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MapSquare
import com.trektalk.design.components.PillBar
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.mapPicture
import com.trektalk.design.components.squareAround
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Place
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
    val bounds = areas.orEmpty().filter { it.bounds != null }.maxByOrNull { it.id }?.bounds
    if (bounds != null) {
        return squareAround(bounds.south, bounds.west, bounds.north, bounds.east, side).copy(high = high)
    }
    if (position == null) return null
    val latitude = rounded(position.latitude)
    val longitude = rounded(position.longitude)
    return squareAround(
        latitude - AROUND_PLACE, longitude - AROUND_PLACE, latitude + AROUND_PLACE, longitude + AROUND_PLACE, side,
    ).copy(high = high)
}

/** The offline maps in short. Screen readers get all of it together. */
@Composable
internal fun MapsCard(maps: OfflineMapsState) {
    val page = LocalPageColors.current
    val areas = maps.areas
    val area = areas?.let(::unfinished)
    val title = stringResource(DesignR.string.offline_maps)
    val figure = when {
        areas == null -> null

        areas.isEmpty() -> stringResource(R.string.profile_no_areas)

        else -> stringResource(
            R.string.profile_areas_and_size, pluralStringResource(R.plurals.profile_areas, areas.size, areas.size),
            megabytesText(areas.sumOf { it.bytes }),
        )
    }
    val line = when {
        area == null && areas.isNullOrEmpty() -> stringResource(R.string.profile_without_signal)

        area == null -> stringResource(R.string.profile_areas_ready)

        area.state == AreaState.Downloading ->
            stringResource(R.string.profile_area_downloading, area.name, area.percent)

        area.state == AreaState.WaitingForSignal -> stringResource(R.string.profile_area_waiting, area.name)

        area.state == AreaState.TooLarge -> stringResource(R.string.profile_area_too_large, area.name)

        else -> stringResource(R.string.profile_area_paused, area.name)
    }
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
                    Text(line, below, page.quiet, style = MaterialTheme.typography.bodySmall)
                }
                if (area != null && area.state == AreaState.Downloading) {
                    PillBar(area.percent / 100f, Modifier.padding(start = Space.xs, end = Space.xs, top = 10.dp))
                }
            }
            Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(20.dp), tint = page.quiet)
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
    val shown = animateFloatAsState(if (picture == null) 0f else 1f, tween(300), label = "picture")
    if (picture != null) {
        Image(
            picture, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value },
            contentScale = ContentScale.Crop,
        )
    }
}
