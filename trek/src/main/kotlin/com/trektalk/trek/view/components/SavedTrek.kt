package com.trektalk.trek.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.TrekMountain
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatDuration
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.RidgeSky
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.areAnimationsOn
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
import com.trektalk.shared.domain.trek.mountain
import com.trektalk.trek.R
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/** The line follows the way so slowly that the eye can walk along. */
private const val DRAWING_MILLIS = 3_000

/** A number that is not known. */
private const val UNKNOWN = "–"

/** What the sheet shows after a trek was saved. The [mountain] is null until it is worked out. */
@Composable
internal fun SavedTrek(trek: TrekPhase.Saved, mountain: List<Float>?) = Column(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m), Alignment.CenterHorizontally,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val high = roomForMountain()
    if (high != null) {
        // Its place is there before the drawing, so that the sheet does not grow a second time.
        Box(Modifier.fillMaxWidth().height(high), propagateMinConstraints = true) {
            if (mountain != null) Mountain(trek, mountain)
        }
    }
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.saved_title), Modifier.semantics { heading() }, page.content,
            style = type.titleLarge, textAlign = TextAlign.Center,
        )
        val climb = stringResource(R.string.saved_climb, trek.climbMeters?.let(::formatElevation) ?: UNKNOWN)
        val numbers = listOf(formatDistance(trek.distanceMeters), formatDuration(trek.durationMillis), climb)
        Text(
            numbers.joinToString(" · "), color = page.quiet, textAlign = TextAlign.Center,
            // Its own words decide where it begins. Otherwise the first number would stand at the end.
            style = type.bodyLarge.copy(textDirection = TextDirection.Content),
        )
    }
}

@Composable
private fun Mountain(trek: TrekPhase.Saved, heights: List<Float>) {
    // Only once, also if the phone is turned or another tab was open meanwhile.
    var wasDrawn by rememberSaveable(trek.trekId) { mutableStateOf(false) }
    val areOn = areAnimationsOn()
    val shown = remember(trek.trekId) { Animatable(if (wasDrawn || !areOn) 1f else 0f) }
    LaunchedEffect(trek.trekId) {
        wasDrawn = true
        shown.animateTo(1f, Flow.glideFor(DRAWING_MILLIS, delay = Flow.OPEN))
    }
    val sky = remember(trek.endedAt) {
        RidgeSky.at(Instant.ofEpochMilli(trek.endedAt).atZone(ZoneId.systemDefault()).hour)
    }
    TrekMountain(heights, sky, seed = trek.trekId.toInt(), { shown.value })
}

/** How high the drawing may be. On a low screen or with large text the words and the map need the room. */
@Composable
private fun roomForMountain(): Dp? {
    val large = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val room = LocalWindowInfo.current.containerDpSize.height - tabRoom()
    return when {
        room >= 740.dp * large -> 176.dp
        room >= 690.dp * large -> 136.dp
        room >= 640.dp * large -> 96.dp
        else -> null
    }
}

/** The skyline of the [saved] trek, worked out in the [background], because a long trek has thousands of points. */
@Composable
internal fun rememberMountain(saved: TrekView?, background: CoroutineContext): List<Float>? {
    val heights by produceState<List<Float>?>(null, saved?.trek?.id, background) {
        // A card that is closing keeps its mountain until it is gone.
        if (saved == null) return@produceState
        value = null
        value = withContext(background) { mountain(climb(saved.points)) }
    }
    return heights
}
