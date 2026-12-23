package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.ClimbChart
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.climb
import com.trektalk.trek.R
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/** On a shorter way, the wobble of GPS would look like hills. */
private const val LEAST_METERS = 500.0

/** The height along the way walked so far. The mark at its end is where the phone is now. */
@Composable
internal fun ClimbStrip(heights: List<HeightPoint>) = Column(Modifier.widthIn(max = MaxWidth.action)) {
    val title = stringResource(R.string.climb_so_far)
    Text(
        // The drawing below says the same to screen readers.
        title, Modifier.clearAndSetSemantics { },
        color = LocalDeckColors.current.quietContent, style = MaterialTheme.typography.labelMedium,
    )
    ClimbChart(heights, title, height = 76.dp, chosen = heights.lastIndex)
}

/** On a small phone or with large text, the map needs the height more than the climb does. */
@Composable
internal fun hasRoomForClimb(): Boolean {
    val window = LocalWindowInfo.current.containerDpSize
    val least = if (isPanelBeside(window.width, window.height)) 520.dp else 692.dp
    return window.height - tabRoom() >= least * LocalDensity.current.fontScale.coerceAtLeast(1f)
}

/**
 * The climb of these [points], or nothing if there are too few heights. It is worked out in the [background] and only
 * when a point is added, because a long trek has thousands of them.
 */
@Composable
internal fun rememberClimb(points: List<TrackPoint>?, background: CoroutineContext): List<HeightPoint> {
    val heights by produceState(emptyList<HeightPoint>(), points, background) {
        value = if (points == null) {
            emptyList()
        } else {
            withContext(background) {
                climb(points).takeIf { it.isNotEmpty() && it.last().meters >= LEAST_METERS }.orEmpty()
                    .map { HeightPoint(it.meters, it.altitude) }
            }
        }
    }
    return heights
}
