package com.trektalk.sos.view.components

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.LocalSheetMessage
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.vibrate
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.RealTime
import com.trektalk.design.theme.SosHeld
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Holding it for 3 seconds starts an SOS, or for 5 seconds if it goes to all squads. */
@Composable
fun SosButton(viewModel: SosViewModel, onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    // The state changes every second, because it has a clock.
    val hold by remember(state) {
        derivedStateOf { state.value.run { SosHold(audience, squadCount, isOnTrek) } }
    }
    HeldButton(hold, onSend = viewModel::start, onMessage, modifier)
}

/** The button for an SOS as [next] describes it. */
@Composable
internal fun HeldButton(
    next: SosHold, onSend: () -> Unit, onMessage: (String) -> Unit, modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var held by remember { mutableStateOf<SosHold?>(null) }
    var place by remember { mutableStateOf(IntRect.Zero) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val newest by rememberUpdatedState(next)
    val sending by rememberUpdatedState(onSend)
    // A sheet would hide the message of the app.
    val message by rememberUpdatedState(LocalSheetMessage.current ?: onMessage)
    val holdLonger by rememberUpdatedState(stringResource(next.tooShort))
    val description = stringResource(R.string.sos_description)
    val send = stringResource(R.string.send_an_sos)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = TouchSize.sos, minHeight = TouchSize.sosHeight)
            .onGloballyPositioned { place = IntRect(it.positionInWindow().round(), it.size) }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                // A screen reader cannot hold the button, so it asks instead.
                onClick(send) {
                    confirming = true
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val hold = newest
                    val tooShort = holdLonger
                    held = hold
                    var sent = false
                    // The time is a safety rule. With the phone's animations off, a tap would send an SOS.
                    val holding = scope.launch(RealTime) {
                        context.vibrate(40)
                        launch {
                            repeat(hold.millis / 1000 - 1) {
                                delay(1_000)
                                context.vibrate(40)
                            }
                        }
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(hold.millis, easing = LinearEasing))
                        sent = true
                        sending()
                        context.vibrate(500)
                    }
                    SosTouch.began()
                    try {
                        // Turning would build the screen anew, and that ends the hold.
                        activity?.keepOrientation(true)
                        // A finger that slides off in a panic must not stop it. Only lifting it does.
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        activity?.keepOrientation(false)
                        SosTouch.ended()
                        held = null
                        if (!sent && scope.isActive) message(tooShort)
                        if (!sent) holding.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            }
            .sosPill(LocalPageColors.current.sosOutline) { progress.value },
    ) {
        SosLabel()
        val hasCard by remember { derivedStateOf { held?.hasCard(progress.value) == true } }
        held?.takeIf { hasCard }?.let { HoldCard(it, { progress.value }, place) }
    }
    if (confirming) {
        SendSheet(
            next,
            onConfirm = {
                // Once only, and not again after the phone is turned.
                if (confirming) {
                    confirming = false
                    onSend()
                }
            },
            onClose = { confirming = false },
        )
    }
}

private fun Activity.keepOrientation(isKept: Boolean) {
    requestedOrientation = if (isKept) {
        ActivityInfo.SCREEN_ORIENTATION_LOCKED
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

/**
 * A red pill that fills with dark red from the left. The [outline] lies outside of it, so the pill has the same size on
 * a dark ground. [progress] is read only while drawing, because it changes with every frame.
 */
internal fun Modifier.sosPill(outline: Color, progress: () -> Float) = drawBehind {
    val round = size.height / 2
    if (outline.isSpecified) {
        val line = Line.strong.toPx()
        drawRoundRect(
            outline, Offset(-line, -line), Size(size.width + 2 * line, size.height + 2 * line),
            CornerRadius(round + line),
        )
    }
    drawRoundRect(SosRed, cornerRadius = CornerRadius(round))
    val held = progress()
    if (held > 0f) {
        clipRect(right = size.width * held) { drawRoundRect(SosHeld, cornerRadius = CornerRadius(round)) }
    }
}

/** It grows with the phone's text size, but only as far as the places for the button have room. */
@Composable
internal fun SosLabel(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val limited = Density(density.density, density.fontScale.coerceAtMost(LARGE_TEXT))
    CompositionLocalProvider(LocalDensity provides limited) {
        Row(
            // The button says what it does, and screen readers would read this too.
            modifier.padding(horizontal = Space.m).clearAndSetSemantics { },
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(DesignR.drawable.ic_warning), null, Modifier.size(24.dp), tint = Color.White)
            Text(
                "SOS", color = Color.White, maxLines = 1, softWrap = false,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp),
            )
        }
    }
}
