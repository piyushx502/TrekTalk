package com.trektalk.design.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.Space

private const val LOW_BATTERY = 20

/** How full somebody's battery is. A low one also says so in words. */
@Composable
fun BatteryLevel(percent: Int, modifier: Modifier = Modifier) {
    val isLow = percent <= LOW_BATTERY
    val color = if (isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val description = if (isLow) {
        stringResource(R.string.battery_low, percent)
    } else {
        stringResource(R.string.battery, percent)
    }
    Row(
        modifier.clearAndSetSemantics { contentDescription = description },
        Arrangement.spacedBy(Space.xs), Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (isLow) R.string.battery_low else R.string.percent, percent),
            color = color, style = MaterialTheme.typography.labelMedium,
        )
        Canvas(Modifier.size(width = 28.dp, height = 14.dp)) {
            val line = 1.5.dp.toPx()
            val tip = 3.dp.toPx()
            val body = Size(size.width - tip - line, size.height - line)
            drawRoundRect(color, Offset(line / 2, line / 2), body, CornerRadius(2.dp.toPx()), Stroke(line))
            drawRect(color, Offset(size.width - tip, size.height * 0.3f), Size(tip, size.height * 0.4f))
            val filled = (body.width - 3 * line) * percent.coerceIn(0, 100) / 100
            drawRect(color, Offset(2 * line, 2 * line), Size(filled, size.height - 4 * line))
        }
    }
}
