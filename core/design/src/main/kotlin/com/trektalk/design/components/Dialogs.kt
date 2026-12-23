package com.trektalk.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.trektalk.design.theme.Space

/** A dialog whose content scrolls, so that nothing is cut off with large text. */
@Composable
fun TrekTalkDialog(
    onDismiss: () -> Unit,
    title: String?,
    confirm: @Composable () -> Unit,
    dismiss: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = title?.let { { Text(it) } },
    text = {
        Column(
            Modifier.scrollsVisibly(MaterialTheme.colorScheme.outline, outside = Space.m),
            Arrangement.spacedBy(Space.m), content = content,
        )
    },
    confirmButton = {
        // With large text the keys stand below each other. Without a gap, the edge of one would touch the next.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.m, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            dismiss?.invoke()
            confirm()
        }
    },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    textContentColor = MaterialTheme.colorScheme.onSurface,
)

/** Asks before something that matters. It closes first and then does it. */
@Composable
fun Question(
    title: String, text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onClose: () -> Unit,
) = TrekTalkDialog(
    onDismiss = onClose,
    title = title,
    confirm = {
        MainButton(
            confirm,
            onClick = {
                onClose()
                onConfirm()
            },
            isWide = false,
        )
    },
    dismiss = { SecondButton(dismiss, onClose, isWide = false) },
) { Text(text) }
