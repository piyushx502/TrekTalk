package com.trektalk.history.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatDuration
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.formatPace
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.FinishedTrek

/** Written where a height would be a guess. */
private const val UNKNOWN = "–"

private class Fact(@StringRes val label: Int, val value: String, val spoken: String = value)

/** The time, the pace and the climb. Without a single height, nobody knows how much it went up. */
private fun FinishedTrek.facts(): List<Fact> {
    val millis = trek.durationMillis
    return listOf(
        Fact(DesignR.string.time, formatDuration(millis), spokenDuration(millis)),
        Fact(DesignR.string.pace, summary?.let { formatPace(it.distanceMeters, millis) } ?: UNKNOWN),
        Fact(DesignR.string.elevation_gain, summary?.elevationGainMeters?.let(::formatElevation) ?: UNKNOWN),
    )
}

/** With larger text than this, or in a narrow panel, the day and the distance stand below each other. */
private const val LARGE_TEXT = 1.3f

/** A trek has no name but its day. The distance is the largest number. */
@Composable
internal fun TrekHead(trek: FinishedTrek, isNarrow: Boolean, modifier: Modifier = Modifier) {
    val day: @Composable (Modifier) -> Unit = {
        Column(it) {
            Text(
                trek.trek.dateText(), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            )
            Text(
                trek.trek.aboutText(), color = LocalPageColors.current.quiet,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    val distance: @Composable () -> Unit = {
        val style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, lineHeight = 44.sp)
        Value(trek.summary?.let { formatDistance(it.distanceMeters) } ?: UNKNOWN, style = style)
    }
    if (isNarrow || LocalDensity.current.fontScale >= LARGE_TEXT) {
        Column(modifier.fillMaxWidth()) {
            day(Modifier)
            distance()
        }
    } else {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
            day(Modifier.weight(1f))
            distance()
        }
    }
}

/** As many in a row as fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrekFacts(trek: FinishedTrek, modifier: Modifier = Modifier) =
    FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m), Arrangement.spacedBy(Space.s)) {
        trek.facts().forEach { fact ->
            // Screen readers get a number and its meaning together.
            Column(Modifier.widthIn(min = 96.dp).semantics(mergeDescendants = true) { }) {
                Value(fact.value, fact.spoken, MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(fact.label), color = LocalPageColors.current.quiet,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

@Composable
private fun Value(value: String, spoken: String = value, style: TextStyle) = Text(
    // The number stays before its unit in languages that are written from right to left.
    smallUnit(value), if (spoken == value) Modifier else Modifier.semantics { contentDescription = spoken },
    LocalPageColors.current.content, style = style.copy(textDirection = TextDirection.Ltr), maxLines = 1,
)
