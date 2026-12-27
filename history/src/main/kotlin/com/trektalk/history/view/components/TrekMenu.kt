package com.trektalk.history.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.PillSign
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.history.R

/** The height of the sign that opens the menu. */
private val SignHeight = 52.dp

/** The three dots on the page of a trek. A choice that is null is not offered. */
@Composable
internal fun TrekMenu(onExport: (() -> Unit)?, onDelete: (() -> Unit)?) = Box {
    var isOpen by remember { mutableStateOf(false) }
    PillSign(R.drawable.ic_more, stringResource(R.string.more), onClick = { isOpen = true })
    if (isOpen) {
        val below = with(LocalDensity.current) { (SignHeight + Space.xs).roundToPx() }
        Popup(Alignment.TopEnd, IntOffset(0, below), { isOpen = false }, PopupProperties(focusable = true)) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier.width(IntrinsicSize.Max).widthIn(min = 200.dp).shadow(6.dp, shape)
                    .background(LocalPageColors.current.card, shape).padding(vertical = 6.dp),
            ) {
                for ((name, choose) in listOf(R.string.export_gpx to onExport, R.string.delete_trek to onDelete)) {
                    if (choose == null) continue
                    MenuRow(stringResource(name)) {
                        isOpen = false
                        choose()
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().clickable(null, indication = null, role = Role.Button, onClick = onClick)
        .heightIn(min = 54.dp).padding(horizontal = Space.l, vertical = Space.s),
    Alignment.CenterStart,
) { Text(text, color = LocalPageColors.current.content, style = MaterialTheme.typography.bodyLarge) }

/** Asks before a trek is deleted. */
@Composable
internal fun DeleteTrekSheet(onDelete: () -> Unit, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    PageSheet(stringResource(R.string.delete_trek_question), onClose) { close ->
        Column(Modifier.fillMaxWidth().padding(top = Space.l), Arrangement.spacedBy(Space.s)) {
            PillButton(
                stringResource(R.string.delete),
                {
                    close {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onDelete()
                    }
                },
                Modifier.fillMaxWidth(),
            )
            PillButton(stringResource(R.string.keep), { close { } }, Modifier.fillMaxWidth(), isQuiet = true)
        }
    }
}
