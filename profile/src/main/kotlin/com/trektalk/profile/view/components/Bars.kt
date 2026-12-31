package com.trektalk.profile.view.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import com.trektalk.design.components.part
import com.trektalk.design.theme.*
import com.trektalk.profile.R

private const val HIGHEST_BAR = 92f

/** A month or a day without a trek still has a mark that can be found and touched. */
private const val LEAST_BAR = 6f

/** So many bars stand beside each other. There are more days than that, so their row can be moved. */
private const val IN_ROW = 12

/** How high a bar is, in dp. [most] are the metres of the highest one. */
internal fun barHeight(meters: Double, most: Double): Float =
    if (most <= 0) LEAST_BAR else (meters / most * HIGHEST_BAR).toFloat().coerceIn(LEAST_BAR, HIGHEST_BAR)

/** The bar that opens into days: where its middle is, as a part of the width, how high it is, and its color. */
internal class MonthBar(val middle: Float, val height: Float, val color: Color)

/** The months of one year. [opened] is how far one of them has opened into its days, from 0 to 1. */
@Composable
internal fun MonthBars(
    meters: List<Double>, marked: Int, name: @Composable (Int) -> String, opened: () -> Float, canOpen: Boolean,
    onOpen: (Int) -> Unit,
) {
    val most = meters.maxOrNull() ?: 0.0
    val fading = { 1 - part(opened(), 0f, 0.4f) }
    Row(Modifier.fillMaxWidth()) {
        meters.forEachIndexed { month, value ->
            val color = barColor(month == marked)
            val label = stringResource(R.string.profile_show_days)
            val touch = if (canOpen) Modifier.tap(label) { onOpen(month) } else Modifier
            BarColumn(
                monthLetter(month), name(month), month == marked, Modifier.weight(1f).then(touch), fading,
            ) {
                // The marked one is the one that opens. From then on, the days stand in its place.
                val alpha = if (month == marked && opened() > 0f) 0f else fading()
                drawBar(size.width / 2, barHeight(value, most), color.value.copy(alpha = alpha))
            }
        }
    }
}

/** The days of a month. Their bars come out of the bar of the month, [from], and gather in it again. */
@Composable
internal fun DayBars(
    meters: List<Double>, chosen: Int, name: @Composable (Int) -> String, from: MonthBar, opened: () -> Float,
    onChoose: (Int) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    // With large text, two digits need more room than a twelfth.
    val wide = maxOf(maxWidth / IN_ROW, (24 * LocalDensity.current.fontScale).dp)
    val inSight = (maxWidth / wide).toInt()
    val list = rememberLazyListState((chosen - 1 - inSight / 2).coerceIn(0, maxOf(0, meters.size - inSight)))
    val most = meters.maxOrNull() ?: 0.0
    LazyRow(Modifier.fillMaxWidth().selectableGroup(), list) {
        items(meters.size) { index ->
            val day = index + 1
            val color = barColor(day == chosen)
            BarColumn(
                numberText(day), name(day), day == chosen,
                Modifier.width(wide).selectable(
                    day == chosen, interactionSource = null, indication = null, role = Role.RadioButton,
                ) { onChoose(day) },
                letterAlpha = { part(opened(), 0.6f, 1f) },
            ) {
                // It goes to its place first and takes its height a little after, like a liquid.
                val way = leading(opened())
                val rise = following(opened())
                val start = from.middle * list.layoutInfo.viewportSize.width
                val own = list.startOf(index) + size.width / 2
                val move = (start - own) * (1 - way) * if (layoutDirection == LayoutDirection.Rtl) -1 else 1
                drawBar(
                    size.width / 2 + move, lerp(from.height, barHeight(meters[index], most), rise),
                    lerp(from.color, color.value, way),
                )
            }
        }
    }
}

private fun LazyListState.startOf(index: Int): Int =
    layoutInfo.visibleItemsInfo.find { it.index == index }?.offset ?: 0

@Composable
private fun barColor(isChosen: Boolean): State<Color> {
    val page = LocalPageColors.current
    return animateColorAsState(if (isChosen) page.key else page.bar, Flow.open(), label = "bar")
}

/** [middle] is in pixels, and [height] in dp. */
private fun DrawScope.drawBar(middle: Float, height: Float, color: Color) {
    val bar = Size(18.dp.toPx(), height.dp.toPx())
    drawRoundRect(
        color, Offset(middle - bar.width / 2, size.height - bar.height), bar, CornerRadius(bar.minDimension / 2),
    )
}

/** The whole column can be touched, because a bar is narrow and can be very low. */
@Composable
private fun BarColumn(
    letter: String, spoken: String, isChosen: Boolean, modifier: Modifier, letterAlpha: () -> Float,
    bar: DrawScope.() -> Unit,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(
        modifier.heightIn(min = 124.dp).semantics { contentDescription = spoken },
        Arrangement.spacedBy(7.dp, Alignment.Bottom), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(HIGHEST_BAR.dp).drawBehind(bar))
        Text(
            letter, Modifier.graphicsLayer { alpha = letterAlpha() }.clearAndSetSemantics { },
            if (isChosen) page.content else page.quiet, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Visible,
            style = if (isChosen) type.labelSmall else type.bodySmall.copy(fontSize = 14.sp, lineHeight = 18.sp),
        )
    }
}
