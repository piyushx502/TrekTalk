package com.trektalk.history.view.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.*
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.FinishedTrek

/** A trek has no name but its day. The distance is the largest number. */
@Composable
internal fun TrekHead(trek: FinishedTrek, isNarrow: Boolean, modifier: Modifier = Modifier) {
    if (isNarrow || isTextLarge()) {
        Column(modifier.fillMaxWidth()) {
            Day(trek)
            Distance(trek)
        }
    } else {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
            Day(trek, Modifier.weight(1f))
            Distance(trek)
        }
    }
}

@Composable
private fun Day(trek: FinishedTrek, modifier: Modifier = Modifier) = Column(modifier) {
    Text(
        weekdayText(trek.trek.startedAt), Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    QuietText(trek.trek.aboutText())
}

@Composable
private fun Distance(trek: FinishedTrek) = Text(
    smallUnit(trek.summary?.let { formatDistance(it.distanceMeters) } ?: UNKNOWN),
    color = LocalPageColors.current.content, maxLines = 1,
    // The number stays before its unit in languages that are written from right to left.
    style = MaterialTheme.typography.displaySmall
        .copy(fontSize = 42.sp, lineHeight = 44.sp, textDirection = TextDirection.Ltr),
)
