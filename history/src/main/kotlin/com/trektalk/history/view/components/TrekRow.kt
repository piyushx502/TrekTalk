package com.trektalk.history.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.formatDuration
import com.trektalk.design.theme.Space
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.Trek

/**
 * How wide the days are, so that every bar begins below the start of the ruler. Null if large text leaves no room for
 * them beside the bars. They then stand above.
 */
@Composable
internal fun dayColumn(): Dp? {
    val density = LocalDensity.current
    if (density.fontScale >= 1.5f) return null
    return with(density) { MaterialTheme.typography.displayMedium.fontSize.toDp() } * 1.2f
}

/**
 * One trek: the day, and beside it how long it took, in numbers and on the ruler of the list. [entered] goes from 0 to
 * 1 and is read only while drawing.
 */
@Composable
internal fun TrekRow(
    trek: Trek, ruler: HourRuler, dayColumn: Dp?, entered: () -> Float, onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val row = modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)
        .graphicsLayer {
            alpha = entered()
            translationY = (1 - entered()) * 16.dp.toPx()
        }
        .padding(horizontal = Space.l, vertical = Space.s)
    if (dayColumn != null) {
        Row(row) {
            Column(Modifier.width(dayColumn).alignByBaseline().says(trek.spokenDate())) {
                DayAndWeekday(trek)
            }
            Length(trek, ruler, entered, Modifier.weight(1f).alignByBaseline())
        }
    } else {
        Column(row) {
            Row(Modifier.says(trek.spokenDate()), Arrangement.spacedBy(Space.m)) {
                DayAndWeekday(trek, Modifier.alignByBaseline())
            }
            Length(trek, ruler, entered)
        }
    }
}

private fun Modifier.says(text: String) = clearAndSetSemantics { contentDescription = text }

@Composable
private fun DayAndWeekday(trek: Trek, modifier: Modifier = Modifier) {
    Text(trek.dayText(), modifier, style = MaterialTheme.typography.displayMedium)
    Text(trek.weekdayText(), modifier, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Length(trek: Trek, ruler: HourRuler, entered: () -> Float, modifier: Modifier = Modifier) {
    val spoken = stringResource(R.string.duration_spoken, spokenDuration(trek.durationMillis))
    Column(modifier, Arrangement.spacedBy(Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatDuration(trek.durationMillis), Modifier.weight(1f).semantics { contentDescription = spoken },
                style = MaterialTheme.typography.headlineLarge,
            )
            Chevron()
        }
        HourBar(ruler, trek.durationMillis, grown = entered)
        Text(
            trek.aboutText(), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
