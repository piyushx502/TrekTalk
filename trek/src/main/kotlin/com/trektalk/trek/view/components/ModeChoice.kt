package com.trektalk.trek.view.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.pressedGround
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.glide
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.R

/**
 * The two ways to record, as two cards. The chosen one is mint and has a tick. They stand side by side, or below each
 * other if large text leaves no room.
 */
@Composable
fun ModeChoice(mode: TrackingMode, onMode: (TrackingMode) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val choose: (TrackingMode) -> Unit = {
        if (it != mode) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onMode(it)
        }
    }
    Layout(
        content = { for (each in TrackingMode.entries) Choice(each, each == mode) { choose(each) } },
        modifier = modifier.widthIn(max = MaxWidth.action).fillMaxWidth().selectableGroup(),
    ) { both, limits ->
        val gap = Space.s.roundToPx()
        val half = (limits.maxWidth - gap) / 2
        // No word is ever broken only to keep the cards side by side.
        val isBeside = both.all { it.minIntrinsicWidth(Constraints.Infinity) <= half }
        val width = if (isBeside) half else limits.maxWidth
        // Both are as high as the higher one, so that they look like one choice.
        val size = Constraints.fixed(width, both.maxOf { it.minIntrinsicHeight(width) })
        val (first, second) = both.map { it.measure(size) }
        layout(limits.maxWidth, if (isBeside) size.maxHeight else 2 * size.maxHeight + gap) {
            first.placeRelative(0, 0)
            if (isBeside) {
                second.placeRelative(limits.maxWidth - width, 0)
            } else {
                second.placeRelative(0, size.maxHeight + gap)
            }
        }
    }
}

/** For the trek that is running: a quiet button that opens the same two cards. */
@Composable
internal fun ModeChange(mode: TrackingMode, enabled: Boolean, onChange: (TrackingMode) -> Unit) = Column(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s), Alignment.CenterHorizontally,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val words = if (isOpen) {
        stringResource(R.string.change_mode_close, stringResource(mode.label))
    } else {
        stringResource(R.string.change_mode)
    }
    // It keeps its room while it is off, so that the sheet does not move.
    PillButton(
        words, { isOpen = !isOpen }, Modifier.widthIn(max = MaxWidth.action).fillMaxWidth(), isQuiet = true,
        enabled = enabled,
    )
    if (isOpen && enabled) {
        ModeChoice(mode, {
            isOpen = false
            onChange(it)
        })
    }
}

@Composable
private fun Choice(mode: TrackingMode, isChosen: Boolean, onChoose: () -> Unit) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val touches = remember { MutableInteractionSource() }
    val ground by softly(if (isChosen) page.tile else page.card)
    val detail by softly(if (isChosen) page.content else page.quiet)
    val (short, full) = when (mode) {
        TrackingMode.Endurance -> R.string.endurance_short to R.string.endurance_text
        TrackingMode.Performance -> R.string.performance_short to R.string.performance_text
    }
    val explanation = stringResource(full)
    Column(
        Modifier.selectable(isChosen, touches, indication = null, role = Role.RadioButton, onClick = onChoose)
            .background(touches.pressedGround(ground), SmallCard)
            .heightIn(min = TouchSize.button).padding(horizontal = Space.m, vertical = Space.m),
        Arrangement.spacedBy(3.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(mode.label), Modifier.weight(1f), page.content, style = type.titleSmall)
            TickBox(isChosen)
        }
        Text(
            stringResource(short), Modifier.clearAndSetSemantics { contentDescription = explanation },
            detail, style = type.bodySmall,
        )
    }
}

/** It grows with the text. Colours alone would not tell everybody which card is chosen. */
@Composable
private fun TickBox(isChosen: Boolean) {
    val page = LocalPageColors.current
    val side = with(LocalDensity.current) { 20.sp.toDp() }
    val shape = RoundedCornerShape(percent = 30)
    val fill by softly(if (isChosen) page.key else page.key.copy(alpha = 0f))
    val edge by softly(if (isChosen) page.key else page.content)
    val tick by softly(if (isChosen) page.onKey else page.onKey.copy(alpha = 0f))
    Box(Modifier.size(side).background(fill, shape).border(Line.strong, edge, shape), Alignment.Center) {
        Icon(painterResource(DesignR.drawable.ic_check), null, Modifier.size(side * 0.75f), tint = tick)
    }
}

/** The new colour comes slowly and evenly, or at once if the phone's animations are off. */
@Composable
private fun softly(color: Color): State<Color> =
    animateColorAsState(color, glide(), label = "choice")

internal val TrackingMode.label
    get() = when (this) {
        TrackingMode.Endurance -> R.string.endurance
        TrackingMode.Performance -> R.string.performance
    }
