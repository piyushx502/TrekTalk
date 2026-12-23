package com.trektalk.history.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatDuration
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.formatPace
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.TrekView

/** Written where a height would be a guess. */
private const val UNKNOWN = "–"

private class Fact(@StringRes val label: Int, val value: String, val spoken: String = value)

/** The time, the pace and the climb. Without a single height, nobody knows how much it went up. */
private fun TrekView.facts(): List<Fact> {
    val millis = trek.durationMillis
    val hasHeights = points.any { it.altitude != null }
    return listOf(
        Fact(DesignR.string.time, formatDuration(millis), spokenDuration(millis)),
        Fact(DesignR.string.pace, formatPace(stats.distanceMeters, millis)),
        Fact(DesignR.string.elevation_gain, if (hasHeights) formatElevation(stats.elevationGainMeters) else UNKNOWN),
    )
}

/** The distance, and beside it the rest as a small table. It is low, because the map needs the height. */
@Composable
internal fun TrekTable(view: TrekView, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth(), Arrangement.spacedBy(Space.xl), Alignment.CenterVertically,
) {
    Figure(
        formatDistance(view.stats.distanceMeters), stringResource(DesignR.string.distance),
        MaterialTheme.typography.displayMedium,
    )
    Column(Modifier.weight(1f)) {
        view.facts().forEach { fact ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
                Text(
                    stringResource(fact.label), Modifier.weight(1f).alignByBaseline(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                Value(fact.value, fact.spoken, MaterialTheme.typography.headlineSmall, Modifier.alignByBaseline())
            }
        }
    }
}

/** The same in one line, for a wide and low window. */
@Composable
internal fun TrekLine(view: TrekView, modifier: Modifier = Modifier) =
    Row(modifier, Arrangement.spacedBy(Space.l), Alignment.Bottom) {
        val style = MaterialTheme.typography.headlineSmall
        Figure(formatDistance(view.stats.distanceMeters), stringResource(DesignR.string.distance), style)
        view.facts().forEach { Figure(it.value, stringResource(it.label), style, it.spoken) }
    }

/** As many in a row as fit, for large text. */
@Composable
internal fun TrekFlow(view: TrekView, quiet: Color, modifier: Modifier = Modifier) =
    FlowRow(modifier, Arrangement.spacedBy(Space.xl), Arrangement.spacedBy(Space.m)) {
        val style = MaterialTheme.typography.headlineLarge
        // Two columns, as long as each figure fits into one.
        val column = Modifier.widthIn(min = 152.dp)
        Figure(
            formatDistance(view.stats.distanceMeters), stringResource(DesignR.string.distance), style, quiet = quiet,
            modifier = column,
        )
        view.facts().forEach { Figure(it.value, stringResource(it.label), style, it.spoken, quiet, column) }
    }

/** A number with what it means below it. Screen readers get both together. */
@Composable
internal fun Figure(
    value: String, label: String, style: TextStyle, spoken: String = value,
    quiet: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier,
) = Column(modifier.semantics(mergeDescendants = true) { }) {
    Value(value, spoken, style)
    Text(label, color = quiet, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Value(value: String, spoken: String, style: TextStyle, modifier: Modifier = Modifier) = Text(
    // The number stays before its unit in languages that are written from right to left.
    smallUnit(value),
    if (spoken == value) modifier else modifier.semantics { contentDescription = spoken },
    color = LocalContentColor.current, style = style.copy(textDirection = TextDirection.Ltr), maxLines = 1,
)
