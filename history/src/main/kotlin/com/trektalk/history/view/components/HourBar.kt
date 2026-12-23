package com.trektalk.history.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.RulerHeight
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.drawRuler
import com.trektalk.history.R

private val BarHeight = 18.dp

/** Even a trek of a few minutes can be seen. */
private val LeastBar = 4.dp

/** The hours that every trek in the list is measured with. Screen readers get each time in words instead. */
@Composable
internal fun HourScale(ruler: HourRuler, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().clearAndSetSemantics { }) {
        val labels = ruler.labels
        Layout(
            content = {
                labels.forEach { hours ->
                    Text(
                        if (hours == labels.last()) stringResource(R.string.hours, hours) else hours.toString(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    )
                }
            },
        ) { texts, limits ->
            val placed = texts.map { it.measure(limits.copy(minWidth = 0)) }
            layout(limits.maxWidth, placed.maxOf { it.height }) {
                placed.forEachIndexed { i, text ->
                    val middle = limits.maxWidth * i / placed.lastIndex - text.width / 2
                    // The first and the last number stay inside the ruler.
                    text.placeRelative(middle.coerceIn(0, limits.maxWidth - text.width), 0)
                }
            }
        }
        val color = MaterialTheme.colorScheme.onSurface
        Canvas(Modifier.fillMaxWidth().height(RulerHeight)) {
            drawRuler(ruler.marks, ruler.longMarkEvery, color, top = 0f)
        }
    }

/**
 * How long a trek took, below the ruler of the list. Thin lines lead up to its numbers. The end of a trek that is
 * longer than the ruler is cut open. [grown] is read only while drawing.
 */
@Composable
internal fun HourBar(ruler: HourRuler, millis: Long, grown: () -> Float, modifier: Modifier = Modifier) {
    val bar = MaterialTheme.colorScheme.tertiary
    val ground = MaterialTheme.colorScheme.surface
    val lines = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(BarHeight).clearAndSetSemantics { }) {
        val line = 2.dp.toPx()
        ruler.labels.forEach { hours ->
            val x = (size.width - line) * hours / ruler.hours
            drawRect(lines, Offset(alongRuler(x, line), 0f), Size(line, size.height))
        }
        val length = (size.width * ruler.part(millis)).coerceAtLeast(LeastBar.toPx()) * grown()
        val height = size.height - 2 * line
        drawRect(bar, Offset(alongRuler(0f, length), line), Size(length, height))
        if (ruler.isPastEnd(millis)) {
            for (gap in 1..3) {
                val x = size.width - gap * 4 * line
                drawRect(ground, Offset(alongRuler(x, line), 0f), Size(line, size.height))
            }
        }
    }
}
