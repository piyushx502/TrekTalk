package com.trektalk.sos.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Question
import com.trektalk.design.components.keyTravel
import com.trektalk.design.components.vibrate
import com.trektalk.design.theme.RealTime
import com.trektalk.design.theme.SosEdge
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_MILLIS = 3_000

/** How far the button goes down under a finger. */
private val Travel = 3.dp

/** Holding it for 3 seconds starts an SOS. */
@Composable
fun SosButton(viewModel: SosViewModel, onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isDown by remember { mutableStateOf(false) }
    val travel = keyTravel(isDown)
    var confirming by remember { mutableStateOf(false) }
    val message by rememberUpdatedState(onMessage)
    val holdLonger by rememberUpdatedState(stringResource(R.string.sos_hold))
    val description = stringResource(R.string.sos_description)
    val send = stringResource(R.string.send_an_sos)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(TouchSize.sos)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                // A screen reader cannot hold the button, so it asks instead.
                onClick(send) {
                    confirming = true
                    true
                }
            }
            .pointerInput(viewModel) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    isDown = true
                    // The 3 seconds are a safety rule. With the phone's animations off, a tap would send an SOS.
                    val holding = scope.launch(RealTime) {
                        context.vibrate(40)
                        launch {
                            repeat(HOLD_MILLIS / 1000 - 1) {
                                delay(1_000)
                                context.vibrate(40)
                            }
                        }
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing))
                        viewModel.start()
                        context.vibrate(500)
                    }
                    try {
                        // A finger that slides off in a panic must not stop it. Only lifting it does.
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        isDown = false
                        if (progress.value < 1f) message(holdLonger)
                        holding.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            }
            .sosKey(progress = { progress.value }, travel = { travel.value }),
    ) { SosLabel(Modifier.graphicsLayer { translationY = travel.value.coerceIn(0f, 1f) * Travel.toPx() }) }
    if (confirming) {
        SosQuestion(
            hasSquad = viewModel.state.collectAsStateWithLifecycle().value.roomId != null,
            onConfirm = viewModel::start,
            onClose = { confirming = false },
        )
    }
}

/**
 * A red disc with a white ring and a dark edge. The ring is seen on dark ground, the edge on light ground. It goes down
 * onto its edge under a finger; the area that can be touched stays where it is. Both values are read only while
 * drawing, because they change with every frame.
 */
internal fun Modifier.sosKey(progress: () -> Float, travel: () -> Float) = drawBehind {
    val held = progress()
    if (held > 0f) drawHeld(held)
    drawCircle(SosEdge)
    val radius = size.minDimension / 2 - 3.dp.toPx()
    val face = Offset(center.x, center.y - 1.dp.toPx() + travel().coerceIn(0f, 1f) * Travel.toPx())
    drawCircle(Color.White, radius, face)
    drawCircle(SosRed, radius - 5.dp.toPx(), face)
}

/** A finger covers the button, so this ring lies around it. It fills in 3 seconds, and each has a mark at its end. */
private fun DrawScope.drawHeld(held: Float) {
    val width = 11.dp.toPx()
    val inner = size.minDimension / 2
    val middle = inner + width / 2
    drawCircle(SosEdge, inner + width)
    drawArc(
        Color.White, -90f, 360f * held, useCenter = false, Offset(center.x - middle, center.y - middle),
        Size(2 * middle, 2 * middle), style = Stroke(width - 4.dp.toPx()),
    )
    val seconds = HOLD_MILLIS / 1000
    for (second in 1..seconds) {
        val isPassed = held * seconds >= second
        rotate(360f * second / seconds) {
            // The gap keeps a mark apart from the white next to it.
            val from = Offset(center.x, center.y - inner - width)
            val to = Offset(center.x, center.y - inner)
            drawLine(SosEdge, from, to, 11.dp.toPx())
            drawLine(if (isPassed) SosRed else Color.White, from, to, 5.dp.toPx())
        }
    }
}

/** It grows with the phone's text size, but only as far as the disc has room. */
@Composable
internal fun SosLabel(modifier: Modifier) {
    val density = LocalDensity.current
    val limited = Density(density.density, density.fontScale.coerceAtMost(LARGE_TEXT))
    CompositionLocalProvider(LocalDensity provides limited) {
        Text(
            "SOS", color = Color.White, style = MaterialTheme.typography.headlineSmall,
            maxLines = 1, softWrap = false,
            // The button says what it does, and screen readers would read this too.
            modifier = modifier.clearAndSetSemantics { },
        )
    }
}

@Composable
private fun SosQuestion(hasSquad: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) = Question(
    title = stringResource(R.string.sos_question),
    text = stringResource(if (hasSquad) R.string.sos_question_text else R.string.sos_no_squad),
    confirm = stringResource(R.string.send_sos),
    dismiss = stringResource(DesignR.string.cancel),
    onConfirm = onConfirm,
    onClose = onClose,
)
