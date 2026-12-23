package com.trektalk.maps.view.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.trektalk.design.components.Question
import com.trektalk.maps.R
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

@Composable
internal fun DeleteAreaDialog(area: Area, onDelete: () -> Unit, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val isComplete = area.state == AreaState.Complete
    Question(
        title = stringResource(if (isComplete) R.string.delete_area else R.string.cancel_area, area.name),
        text = stringResource(R.string.delete_area_text),
        confirm = stringResource(R.string.delete),
        dismiss = stringResource(R.string.keep),
        onConfirm = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onDelete()
        },
        onClose = onClose,
    )
}
