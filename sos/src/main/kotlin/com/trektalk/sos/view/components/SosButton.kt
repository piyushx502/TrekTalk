package com.trektalk.sos.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.vibrate
import com.trektalk.design.theme.SosRed
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_MILLIS = 3_000

/** Holding it for 3 seconds starts an SOS. */
@Composable
fun SosButton(viewModel: SosViewModel, onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var confirming by remember { mutableStateOf(false) }
    val message by rememberUpdatedState(onMessage)
    val holdLonger by rememberUpdatedState(stringResource(R.string.sos_hold))
    val description = stringResource(R.string.sos_description)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(72.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                // A screen reader cannot hold the button, so it asks instead.
                onClick {
                    confirming = true
                    true
                }
            }
            .pointerInput(viewModel) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val holding = scope.launch {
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
                        if (progress.value < 1f) message(holdLonger)
                        holding.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            },
    ) {
        Surface(color = SosRed, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(60.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text("SOS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        if (progress.value > 0f) {
            CircularProgressIndicator(
                progress = { progress.value },
                color = SosRed,
                trackColor = Color.White,
                strokeWidth = 6.dp,
                modifier = Modifier.size(72.dp),
            )
        }
    }
    if (confirming) {
        SosQuestion(
            onConfirm = {
                confirming = false
                viewModel.start()
            },
            onClose = { confirming = false },
        )
    }
}

@Composable
private fun SosQuestion(onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.sos_question)) },
        text = { Text(stringResource(R.string.sos_question_text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.send_sos)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(DesignR.string.cancel)) } },
    )
}
