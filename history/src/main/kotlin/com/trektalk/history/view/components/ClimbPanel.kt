package com.trektalk.history.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.trektalk.design.components.ClimbChart
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.Space
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.ClimbPoint

/**
 * The climb, and above it the height at the [chosen] place. Until a place is chosen, the highest and the lowest one
 * stand there. Both look the same, so that nothing moves under the finger.
 */
@Composable
internal fun ClimbPanel(climb: List<ClimbPoint>, chosen: Int?, onChoose: (Int) -> Unit, chartHeight: Dp) {
    if (climb.isEmpty()) return
    val heights = remember(climb) { climb.map { HeightPoint(it.meters, it.altitude) } }
    val highest = remember(climb) { formatElevation(climb.maxOf { it.altitude }) }
    val lowest = remember(climb) { formatElevation(climb.minOf { it.altitude }) }
    val place = chosen?.let(climb::getOrNull)
    val quiet = LocalDeckColors.current.quietContent
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
            val (first, second) = if (place == null) {
                (highest to R.string.highest) to (lowest to R.string.lowest)
            } else {
                (formatElevation(place.altitude) to R.string.height_here) to
                    (formatDistance(place.meters) to R.string.from_the_start)
            }
            for ((value, label) in listOf(first, second)) {
                Figure(value, stringResource(label), type.headlineLarge, quiet = quiet, modifier = Modifier.weight(1f))
            }
        }
        ClimbChart(
            heights,
            description = stringResource(R.string.climb_chart, highest, lowest),
            height = chartHeight,
            chosen = chosen,
            chosenText = place?.let {
                stringResource(R.string.place_spoken, formatElevation(it.altitude), formatDistance(it.meters))
            },
            onChoose = onChoose,
        )
        Text(stringResource(R.string.slide_along), color = quiet, style = type.bodySmall)
    }
}
