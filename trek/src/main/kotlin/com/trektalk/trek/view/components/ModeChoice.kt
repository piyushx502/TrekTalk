package com.trektalk.trek.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.KeyDefaults
import com.trektalk.design.components.KeyDepth
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.keyFace
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.R
import kotlin.math.roundToInt

/** How far the key stays away from the edge of its track. */
private val TrackEdge = 4.dp

/**
 * The two ways to record: a key that slides in its track to the chosen one. They stand side by side, or below each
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
    val deck = LocalDeckColors.current
    val shape = MaterialTheme.shapes.medium
    val slid by animateFloatAsState(
        if (mode == TrackingMode.Endurance) 0f else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "mode",
    )
    Layout(
        content = {
            Box(Modifier.keyFace(MaterialTheme.shapes.small, KeyDefaults.pale(), KeyDepth.small) { 0f })
            for (each in TrackingMode.entries) Choice(each, each == mode) { choose(each) }
        },
        modifier = modifier.widthIn(max = MaxWidth.action).fillMaxWidth()
            .background(deck.recess, shape).border(Line.border, deck.quietContent.copy(alpha = 0.72f), shape)
            .padding(TrackEdge).selectableGroup(),
    ) { (key, first, second), limits ->
        val both = listOf(first, second)
        val half = limits.maxWidth / 2
        val isBeside = both.all { it.minIntrinsicWidth(Constraints.Infinity) <= half }
        val width = if (isBeside) half else limits.maxWidth
        val height = both.maxOf { it.minIntrinsicHeight(width) }
        val size = Constraints.fixed(width, height)
        val placedKey = key.measure(size)
        val placedFirst = first.measure(size)
        val placedSecond = second.measure(size)
        val x = if (isBeside) limits.maxWidth - width else 0
        val y = if (isBeside) 0 else height
        layout(limits.maxWidth, y + height) {
            // Read only here, so that a slide places the key again and measures nothing.
            placedKey.placeRelative((x * slid).roundToInt(), (y * slid).roundToInt())
            placedFirst.placeRelative(0, 0)
            placedSecond.placeRelative(x, y)
        }
    }
}

@Composable
private fun Choice(mode: TrackingMode, isChosen: Boolean, onChoose: () -> Unit) {
    val deck = LocalDeckColors.current
    val type = MaterialTheme.typography
    val color = if (isChosen) deck.onPaleKey else deck.content
    val (short, full) = when (mode) {
        TrackingMode.Endurance -> R.string.endurance_short to R.string.endurance_text
        TrackingMode.Performance -> R.string.performance_short to R.string.performance_text
    }
    val explanation = stringResource(full)
    Column(
        Modifier.clip(MaterialTheme.shapes.small)
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose)
            .heightIn(min = TouchSize.button)
            .padding(start = Space.m, end = Space.m, top = Space.s, bottom = Space.s + KeyDepth.small),
        Arrangement.spacedBy(Space.xs),
    ) {
        Text(stringResource(mode.label), color = color, style = type.labelLarge)
        ModeTicks(mode, seconds = 60, color, Modifier.fillMaxWidth().padding(vertical = 2.dp))
        Text(
            stringResource(short), Modifier.clearAndSetSemantics { contentDescription = explanation },
            color, style = type.bodySmall,
        )
    }
}

internal val TrackingMode.label
    get() = when (this) {
        TrackingMode.Endurance -> R.string.endurance
        TrackingMode.Performance -> R.string.performance
    }

/** One small mark is as much time as passes between two positions in the more exact mode. */
private val STEP_MILLIS = TrackingMode.entries.minOf { it.intervalMillis }

/**
 * How often a mode saves the position, drawn to scale: a piece of time as long as [seconds], with a high mark for each
 * position. It must also be written in words, because screen readers skip it.
 */
@Composable
internal fun ModeTicks(mode: TrackingMode, seconds: Int, color: Color, modifier: Modifier = Modifier) =
    Canvas(modifier.height(12.dp).clearAndSetSemantics { }) {
        val line = Line.strong.toPx()
        val steps = (seconds * 1_000L / STEP_MILLIS).toInt()
        for (step in 0..steps) {
            val isSaved = step * STEP_MILLIS % mode.intervalMillis == 0L
            val height = if (isSaved) size.height else size.height * 0.35f
            val x = alongRuler((size.width - line) * step / steps, line)
            drawRect(color, Offset(x, size.height - height), Size(line, height), alpha = if (isSaved) 1f else 0.6f)
        }
    }
