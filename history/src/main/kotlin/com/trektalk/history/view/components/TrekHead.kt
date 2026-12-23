package com.trektalk.history.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.FinishedTrek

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
        Text(
            // The number stays before its unit in languages that are written from right to left.
            smallUnit(trek.summary?.let { formatDistance(it.distanceMeters) } ?: UNKNOWN),
            color = LocalPageColors.current.content, style = style.copy(textDirection = TextDirection.Ltr),
            maxLines = 1,
        )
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
