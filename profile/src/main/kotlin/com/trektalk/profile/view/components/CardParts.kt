package com.trektalk.profile.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R

/** With larger text, two things no longer fit beside each other. */
private const val LARGE_TEXT = 1.3f

@Composable
internal fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT

/** The name of a card, and a figure at its end, or below it if there is no room. With [onBack] the name leads back. */
@Composable
internal fun CardHead(
    title: String, modifier: Modifier = Modifier, figure: String? = null, onBack: (() -> Unit)? = null,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val name: @Composable (Modifier) -> Unit = {
        if (onBack == null) {
            Text(title, it.semantics { heading() }, page.content, style = type.titleMedium)
        } else {
            BackName(title, onBack, it)
        }
    }
    val number: @Composable (Modifier) -> Unit = {
        if (figure != null) FlowSwap(figure, it) { words -> Text(words, color = page.quiet, style = type.labelMedium) }
    }
    if (isLargeText()) {
        Column(modifier.fillMaxWidth().padding(horizontal = Space.xs)) {
            name(Modifier)
            number(Modifier)
        }
    } else {
        FlowRow(modifier.fillMaxWidth().padding(horizontal = Space.xs), Arrangement.SpaceBetween) {
            name(Modifier.padding(end = Space.m).alignByBaseline())
            number(Modifier.alignByBaseline())
        }
    }
}

/** As high as a name without an arrow, so that nothing below it moves. */
@Composable
private fun BackName(title: String, onBack: () -> Unit, modifier: Modifier) {
    val page = LocalPageColors.current
    Row(
        modifier.clickable(
            interactionSource = null, indication = null, role = Role.Button,
            onClickLabel = stringResource(R.string.profile_show_year), onClick = onBack,
        ),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(DesignR.drawable.ic_back), null, Modifier.size(20.dp), tint = page.content)
        Text(title, color = page.content, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * A number with a small unit, or a dash if [value] is null. It is never cut off, but gets smaller if it does not fit.
 * [spoken] is what a screen reader says instead.
 */
@Composable
internal fun Figure(
    value: String?, modifier: Modifier = Modifier, spoken: String? = null,
    color: Color = LocalPageColors.current.content, style: TextStyle = MaterialTheme.typography.headlineSmall,
) {
    val words = if (value == null) stringResource(R.string.profile_not_known) else spoken
    Text(
        smallUnit(value ?: UNKNOWN),
        if (words == null) modifier else modifier.semantics { contentDescription = words },
        color, maxLines = 1, softWrap = false,
        // The number stays before its unit in languages that are written from right to left.
        style = style.copy(textDirection = TextDirection.Ltr),
        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = style.fontSize),
    )
}
