package com.trektalk.maps.view.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.trektalk.maps.R
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

@Composable
internal fun DeleteAreaDialog(area: Area, onDelete: () -> Unit, onClose: () -> Unit) {
    val isComplete = area.state == AreaState.Complete
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (isComplete) R.string.delete_area else R.string.cancel_area, area.name)) },
        text = { Text(stringResource(R.string.delete_area_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    onDelete()
                },
            ) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.keep)) } },
    )
}
