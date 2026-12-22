package com.trektalk.squad.view.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun TalkButton(
    text: String,
    isTalking: Boolean,
    isEnabled: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    val enabled by rememberUpdatedState(isEnabled)
    val talking by rememberUpdatedState(isTalking)
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val colors = MaterialTheme.colorScheme
    Surface(
        color = when {
            isTalking -> colors.error
            isEnabled -> colors.primary
            else -> colors.surfaceVariant
        },
        contentColor = when {
            isTalking -> colors.onError
            isEnabled -> colors.onPrimary
            else -> colors.onSurfaceVariant
        },
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            // With a screen reader, one tap starts and the next one stops, because holding is not possible.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    if (talking) {
                        release()
                    } else if (enabled) {
                        press()
                    }
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (!enabled || talking) return@awaitEachGesture
                    press()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        release() // Also if the button disappears while it is held.
                    }
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.titleLarge)
        }
    }
}
