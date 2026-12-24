package com.trektalk.maps.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.maps.R
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

/** Asks before an area is deleted. */
@Composable
internal fun DeleteAreaSheet(area: Area, onDelete: () -> Unit, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    PageSheet(deleteQuestion(area), onClose) { close ->
        DeleteChoice(
            onDelete = {
                close {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDelete()
                }
            },
            onKeep = { close { } },
        )
    }
}

@Composable
internal fun deleteQuestion(area: Area): String {
    val isRunning = area.state == AreaState.Downloading || area.state == AreaState.WaitingForSignal
    return stringResource(if (isRunning) R.string.cancel_area else R.string.delete_area, area.name)
}

/** What stands below the question. */
@Composable
internal fun DeleteChoice(onDelete: () -> Unit, onKeep: () -> Unit) =
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s)) {
        Text(
            stringResource(R.string.delete_area_text),
            Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s, bottom = Space.l),
            LocalPageColors.current.quiet, style = MaterialTheme.typography.bodyLarge,
        )
        PillButton(stringResource(R.string.delete), onDelete, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.keep), onKeep, Modifier.fillMaxWidth(), isQuiet = true)
    }
