package com.trektalk.trek.view.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.SheetColumn
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R
import kotlinx.coroutines.delay

/** What the sheet shows, and nothing more: it is compared often, and a long trek has thousands of points. */
@Immutable
internal sealed interface TrekPhase {
    /** The mode to start with, or null if Profile has chosen one, so that nothing is asked here. */
    data class Before(
        val mode: TrackingMode?,
        /** A squad that is on a trek without this phone. */
        val onTrek: SquadSummary? = null,
    ) : TrekPhase

    data class Recording(
        val mode: TrackingMode,
        val startedAt: Long,
        val distanceMeters: Double,
        val elevationGainMeters: Double,
        val hasPosition: Boolean,
        val isGpsOn: Boolean,
        val isSosActive: Boolean,
        val isSquadUnreachable: Boolean,
    ) : TrekPhase

    data object Interrupted : TrekPhase

    /** The trek that was finished just now. The [climbMeters] are null if no height was measured. */
    data class Saved(
        val trekId: Long, val endedAt: Long, val durationMillis: Long, val distanceMeters: Double,
        val climbMeters: Double?,
    ) : TrekPhase
}

internal fun TrekState.phase(mode: TrackingMode?): TrekPhase {
    val current = current
        ?: return saved?.savedPhase() ?: TrekPhase.Before(mode, company.treksToJoin.firstOrNull())
    if (!isRecording) return TrekPhase.Interrupted
    return TrekPhase.Recording(
        current.trek.mode, current.trek.startedAt, current.stats.distanceMeters, current.stats.elevationGainMeters,
        hasPosition = current.points.isNotEmpty(), isGpsOn, isSosActive, isSquadUnreachable,
    )
}

private fun TrekView.savedPhase() = TrekPhase.Saved(
    trek.id, trek.endedAt ?: trek.startedAt, trek.durationMillis, stats.distanceMeters,
    stats.elevationGainMeters.takeIf { _ -> points.any { it.altitude != null } },
)

/**
 * The old phase gathers and the new one opens. The size changes at once, because the sheet around it glides to its new
 * height.
 * [content] must draw what it is given, because the old phase stays for a moment after the state has moved on. What is
 * shown can only be touched while it is the [latest] phase.
 */
@Composable
private fun ByPhase(phase: TrekPhase, latest: () -> TrekPhase, content: @Composable PhaseScope.(TrekPhase) -> Unit) {
    val now by rememberUpdatedState(latest)
    AnimatedContent(
        phase,
        Modifier.fillMaxWidth(),
        transitionSpec = {
            fadeIn(Flow.open(delay = Flow.CHANGE)) togetherWith fadeOut(Flow.gather()) using
                SizeTransform { _, _ -> snap() }
        },
        contentKey = { it::class },
        label = "phase",
    ) { shown ->
        val scope = remember(this) { PhaseScope(this) { now()::class == shown::class } }
        val isShown = scope.isShown
        LaunchedEffect(isShown) {
            when {
                !isShown -> scope.isReady = false
                !scope.isReady -> scope.becomeReady()
            }
        }
        Box(Modifier.touchedOnlyIf(scope::isCurrent), propagateMinConstraints = true) { scope.content(shown) }
    }
}

private class PhaseScope(private val shown: AnimatedContentScope, private val isTrue: () -> Boolean) {
    val isShown get() = shown.transition.targetState == EnterExitState.Visible

    /** What is there when the page opens can be used at once. */
    var isReady by mutableStateOf(shown.transition.currentState == EnterExitState.Visible)

    /**
     * A second tap that was meant for the old phase must not press what now stands at the same place. After Finish trek
     * of an interrupted trek, it would start a new one.
     */
    suspend fun becomeReady() {
        delay(SECOND_TAP_MILLIS)
        isReady = true
    }

    /** While a finger holds SOS, a second one must not do anything that could take the button away from it. */
    fun isCurrent() = isShown && isReady && isTrue() && !SosTouch.isHeld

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

/** What scrolls in the sheet. The [climb] has its place while recording, unless it is null. */
@Composable
internal fun PhaseContent(
    phase: TrekPhase, latest: () -> TrekPhase, onMode: (TrackingMode) -> Unit, checkButton: @Composable () -> Unit,
    climb: List<HeightPoint>?, onChangeMode: () -> Unit, mountain: List<Float>?, now: () -> Long = { 0 },
    onJoin: (SquadSummary) -> Unit = {}, onWho: () -> Unit = {},
) = ByPhase(phase, latest) { shown ->
    when (shown) {
        // A little more room above the main button.
        is TrekPhase.Before -> SheetColumn(Modifier.padding(bottom = 10.dp)) {
            // First, so that it is in sight on a small phone with large text too.
            // The check opens a page, so what goes is not found by screen readers any more.
            Box(if (isShown) Modifier else Modifier.clearAndSetSemantics { }) { checkButton() }
            GpsLine()
            if (shown.mode != null) ModeChoice(shown.mode, { mode -> ifStill { onMode(mode) }() })
            val squad = shown.onTrek
            if (squad != null) JoinCard(squad, now, ifStill(onWho), ifStill { onJoin(squad) })
        }

        is TrekPhase.Recording -> SheetColumn {
            val time = elapsedSince(shown.startedAt)
            val elapsed = remember(time) { { time.value } }
            RecordingStatus(shown.mode, shown.isGpsOn, shown.hasPosition, shown.isSquadUnreachable)
            RecordingFigures(shown.distanceMeters, elapsed)
            RecordingTiles(shown.distanceMeters, shown.elevationGainMeters, elapsed)
            if (climb != null) ClimbStrip(climb)
            // Off during an SOS, so that its positions keep coming as often as before.
            ModeKey(enabled = !shown.isSosActive, ifStill(onChangeMode))
        }

        TrekPhase.Interrupted -> InterruptedText()

        is TrekPhase.Saved -> SavedTrek(shown, mountain)
    }
}

/** What is left of the sheet when it is pushed down: the numbers, and a problem if there is one. */
@Composable
internal fun RecordingStrip(phase: TrekPhase.Recording) = Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
    val time = elapsedSince(phase.startedAt)
    if (!phase.isGpsOn || !phase.hasPosition || phase.isSquadUnreachable) {
        RecordingStatus(phase.mode, phase.isGpsOn, phase.hasPosition, phase.isSquadUnreachable)
    }
    StripFigures(phase.distanceMeters, { time.value })
}

/** What always stays in sight below it, unless the sheet is pushed down. */
@Composable
internal fun PhaseActions(
    phase: TrekPhase, latest: () -> TrekPhase, onStart: () -> Unit, onFinish: () -> Unit,
    onFinishInterrupted: () -> Unit, onLook: (Long) -> Unit, onClose: () -> Unit,
) = ByPhase(phase, latest) { shown ->
    val main = Modifier.fillMaxWidth().heightIn(min = 64.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (shown) {
            is TrekPhase.Before -> PillButton(stringResource(R.string.start_trek), ifStill(onStart), main)

            is TrekPhase.Recording -> FinishButton(ifStill(onFinish), shown.isSosActive)

            TrekPhase.Interrupted -> {
                PillButton(stringResource(R.string.continue_trek), ifStill(onStart), main)
                FinishButton(ifStill(onFinishInterrupted), isSosActive = false, keepsRoom = false)
            }

            is TrekPhase.Saved -> {
                PillButton(stringResource(R.string.saved_look), ifStill { onLook(shown.trekId) }, main)
                PillButton(stringResource(DesignR.string.close), ifStill(onClose), main, isQuiet = true)
            }
        }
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
