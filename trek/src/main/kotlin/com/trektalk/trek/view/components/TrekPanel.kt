package com.trektalk.trek.view.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.Notice
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.StateLine
import com.trektalk.design.components.StateLook
import com.trektalk.design.components.TrekFigures
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R
import kotlinx.coroutines.delay

/**
 * What the readout and the deck show, and nothing more: it is compared often, and a long trek has thousands of points.
 */
@Immutable
internal sealed interface TrekPhase {
    data class Before(val mode: TrackingMode) : TrekPhase

    data class Recording(
        val mode: TrackingMode,
        val startedAt: Long,
        val distanceMeters: Double,
        val elevationGainMeters: Double,
        val hasPosition: Boolean,
        val isGpsOn: Boolean,
        val isSosActive: Boolean,
    ) : TrekPhase

    data object Interrupted : TrekPhase
}

internal fun TrekState.phase(mode: TrackingMode): TrekPhase {
    val current = current ?: return TrekPhase.Before(mode)
    if (!isRecording) return TrekPhase.Interrupted
    return TrekPhase.Recording(
        current.trek.mode, current.trek.startedAt, current.stats.distanceMeters, current.stats.elevationGainMeters,
        hasPosition = current.points.isNotEmpty(), isGpsOn, isSosActive,
    )
}

/**
 * Fades when another phase begins. The size changes at once, so that the map is resized only once.
 * [content] must draw what it is given, because the old phase stays for a moment after the state has moved on.
 */
@Composable
private fun ByPhase(
    phase: TrekPhase, space: Arrangement.Vertical,
    content: @Composable PhaseScope.(TrekPhase) -> Unit,
) {
    val fadeIn = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val fadeOut = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        phase,
        Modifier.fillMaxWidth(),
        transitionSpec = { fadeIn(fadeIn) togetherWith fadeOut(fadeOut) using SizeTransform { _, _ -> snap() } },
        contentKey = { it::class },
        label = "phase",
    ) { shown ->
        val scope = remember(this) { PhaseScope(this) }
        Column(Modifier.touchedOnlyIf(scope::isCurrent), space) { scope.content(shown) }
    }
}

private class PhaseScope(private val shown: AnimatedContentScope) {
    fun isCurrent() = shown.transition.targetState == EnterExitState.Visible

    /** A phase that is fading out must not start or finish a trek a second time, with a screen reader either. */
    fun ifStill(action: () -> Unit): () -> Unit = {
        if (isCurrent()) action()
    }
}

/** Takes away every touch otherwise. What is fading out must not do anything any more. */
private fun Modifier.touchedOnlyIf(isCurrent: () -> Boolean) = pointerInput(isCurrent) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (!isCurrent()) event.changes.forEach { it.consume() }
        }
    }
}

/** What is only read: the state and the figures of a trek, above the map. Before a trek there is nothing to read. */
@Composable
internal fun PhaseReadout(phase: TrekPhase) = Box(Modifier.entersOnce()) {
    ByPhase(phase, Arrangement.spacedBy(Space.s)) { shown ->
        when (shown) {
            is TrekPhase.Before -> Unit

            is TrekPhase.Recording -> {
                val elapsed = elapsedSince(shown.startedAt)
                when {
                    !shown.isGpsOn -> Notice(stringResource(R.string.gps_off), isProblem = true)
                    !shown.hasPosition -> StateLine(
                        stringResource(R.string.waiting_for_gps), StateLook.Waiting,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    else -> RecordingLine(shown.mode)
                }
                TrekFigures(shown.distanceMeters, shown.elevationGainMeters, { elapsed.value })
            }

            TrekPhase.Interrupted -> {
                Text(
                    stringResource(DesignR.string.interrupted_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.interrupted_text), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** The state at the start, and at the end the mode with the same marks as on its key. */
@Composable
private fun RecordingLine(mode: TrackingMode) = FlowRow(
    Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    StateLine(stringResource(R.string.recording), StateLook.Good, Modifier.padding(end = Space.l))
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
        ModeTicks(mode, seconds = 24, color, Modifier.width(42.dp))
        Text(stringResource(mode.label), color = color, style = MaterialTheme.typography.labelMedium)
    }
}

/** The part of the deck above its main keys. The [climb] is shown while recording, if there is one. */
@Composable
internal fun PhasePanel(
    phase: TrekPhase, onMode: (TrackingMode) -> Unit, checkButton: @Composable () -> Unit, climb: List<HeightPoint>,
) = ByPhase(phase, Arrangement.spacedBy(Space.m)) { shown ->
    when (shown) {
        is TrekPhase.Before -> {
            // First, so that it is in sight on a small phone with large text too.
            checkButton()
            ModeChoice(shown.mode, onMode)
        }

        is TrekPhase.Recording -> if (climb.isNotEmpty()) ClimbStrip(climb)

        TrekPhase.Interrupted -> Unit
    }
}

@Composable
internal fun PhaseActions(
    phase: TrekPhase, onStart: () -> Unit, onFinish: () -> Unit, onFinishInterrupted: () -> Unit,
) = ByPhase(phase, Arrangement.spacedBy(Space.m)) { shown ->
    when (shown) {
        is TrekPhase.Before ->
            MainButton(stringResource(R.string.start_trek), ifStill(onStart), shape = KeyShape.Go)

        is TrekPhase.Recording -> {
            if (shown.isSosActive) {
                Text(stringResource(R.string.finish_after_sos), style = MaterialTheme.typography.bodyMedium)
            }
            FinishButton(ifStill(onFinish), enabled = !shown.isSosActive)
        }

        TrekPhase.Interrupted -> {
            MainButton(stringResource(R.string.continue_trek), ifStill(onStart), shape = KeyShape.Go)
            FinishButton(ifStill(onFinishInterrupted))
        }
    }
}

@Composable
private fun FinishButton(onClick: () -> Unit, enabled: Boolean = true) = SecondButton(
    stringResource(R.string.finish_trek), onClick, icon = DesignR.drawable.ic_stop, enabled = enabled,
    shape = KeyShape.Stop,
)

/** Slides in the first time it is shown. Coming back from another tab or turning the phone shows it at once. */
@Composable
private fun Modifier.entersOnce(): Modifier {
    var wasShown by rememberSaveable { mutableStateOf(false) }
    val entered = remember { Animatable(if (wasShown) 1f else 0f) }
    val motion = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(Unit) {
        wasShown = true
        entered.animateTo(1f, motion)
    }
    return graphicsLayer {
        alpha = entered.value
        translationY = (entered.value - 1f) * Space.m.toPx()
    }
}

/** Read it only where the time is drawn. Everything else then stays as it is when a second passes. */
@Composable
private fun elapsedSince(startedAt: Long): State<Long> {
    val elapsed = remember(startedAt) { mutableLongStateOf(System.currentTimeMillis() - startedAt) }
    LaunchedEffect(startedAt) {
        while (true) {
            elapsed.longValue = System.currentTimeMillis() - startedAt
            // Until the shown number changes. A plain second would drift, and at times skip a number.
            delay(1_000 - elapsed.longValue.mod(1_000L))
        }
    }
    return elapsed
}
