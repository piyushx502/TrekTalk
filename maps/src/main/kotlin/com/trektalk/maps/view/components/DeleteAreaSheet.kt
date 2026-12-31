package com.trektalk.maps.view.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.trektalk.design.components.DeleteSheet
import com.trektalk.maps.R
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

/** Asks before an area is deleted. */
@Composable
internal fun DeleteAreaSheet(area: Area, onDelete: () -> Unit, onClose: () -> Unit) =
    DeleteSheet(deleteQuestion(area), onDelete, onClose, stringResource(R.string.delete_area_text))

@Composable
internal fun deleteQuestion(area: Area): String =
    stringResource(if (area.isRunning) R.string.cancel_area else R.string.delete_area, area.name)

/** Its download goes on, or will go on by itself. */
internal val Area.isRunning: Boolean get() = state == AreaState.Downloading || state == AreaState.WaitingForSignal
