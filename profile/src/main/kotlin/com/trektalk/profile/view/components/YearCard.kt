package com.trektalk.profile.view.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.TrekYear
import java.time.LocalDate

private const val HIGHEST_BAR = 92f

/** A month without a trek still has a mark that can be found and touched. */
private const val LEAST_BAR = 6f

/** How high the bar of a month is, in dp. [most] are the metres of the best month. */
internal fun barHeight(meters: Double, most: Double): Float =
    if (most <= 0) LEAST_BAR else (meters / most * HIGHEST_BAR).toFloat().coerceIn(LEAST_BAR, HIGHEST_BAR)

/** This year without any kilometres, for as long as they are not known. */
internal fun flatYear(today: LocalDate = LocalDate.now()) =
    TrekYear(today.year, today.monthValue - 1, List(12) { 0.0 })

/** The kilometres of a year. One month is always chosen, at first the present one. [year] is null until it is known. */
@Composable
internal fun YearCard(year: TrekYear?) {
    val shown = year ?: flatYear()
    val most = shown.monthMeters.max()
    var chosen by rememberSaveable(shown.year, shown.thisMonth) { mutableIntStateOf(shown.thisMonth) }

    @Composable
    fun total(month: Int, unknown: String) = stringResource(
        R.string.profile_month_total, monthName(month), year?.let { kilometersText(it.monthMeters[month]) } ?: unknown,
    )
    Column {
        CardHead(
            stringResource(
                R.string.profile_year_total, shown.year.toString(), year?.let { kilometersText(it.meters) } ?: UNKNOWN,
            ),
            figure = total(chosen, UNKNOWN),
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).selectableGroup()) {
            shown.monthMeters.forEachIndexed { month, meters ->
                MonthBar(
                    monthLetter(month), total(month, stringResource(R.string.profile_not_known)),
                    barHeight(meters, most),
                    isChosen = month == chosen, onChoose = { chosen = month }, Modifier.weight(1f),
                )
            }
        }
    }
}

private const val CHOICE_MILLIS = 260

/** The whole column can be touched, because a bar is narrow and can be very low. */
@Composable
private fun MonthBar(
    letter: String, spoken: String, height: Float, isChosen: Boolean, onChoose: () -> Unit, modifier: Modifier,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val color = animateColorAsState(if (isChosen) page.key else page.bar, tween(CHOICE_MILLIS), label = "bar")
    Column(
        modifier.heightIn(min = 124.dp).selectable(
            isChosen, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onChoose,
        ).semantics { contentDescription = spoken },
        Arrangement.spacedBy(7.dp, Alignment.Bottom), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(HIGHEST_BAR.dp), Alignment.BottomCenter) {
            Box(
                Modifier.size(18.dp, height.dp)
                    .drawBehind { drawRoundRect(color.value, cornerRadius = CornerRadius(size.minDimension / 2)) },
            )
        }
        Text(
            letter, Modifier.clearAndSetSemantics { }, if (isChosen) page.content else page.quiet,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            style = if (isChosen) type.labelSmall else type.bodySmall.copy(fontSize = 14.sp, lineHeight = 18.sp),
        )
    }
}
