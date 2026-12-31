package com.trektalk.history.view.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.history.R

/** The height of the sign that opens the menu. */
private val SignHeight = 52.dp

/** The three dots on the page of a trek. A choice that is null is not offered. */
@Composable
internal fun TrekMenu(onExport: (() -> Unit)?, onDelete: (() -> Unit)?) = Box {
    var isOpen by remember { mutableStateOf(false) }
    PillSign(R.drawable.ic_more, stringResource(R.string.more), onClick = { isOpen = true })
    // Even in time, because growsFrom shapes it itself. The menu stays until it has flowed back.
    val part = remember { Animatable(0f) }
    LaunchedEffect(isOpen) {
        val millis = if (isOpen) Flow.OPEN else Flow.GATHER
        part.animateTo(if (isOpen) 1f else 0f, tween(millis, easing = LinearEasing))
    }
    val isShown by remember { derivedStateOf { isOpen || part.value > 0f } }
    if (!isShown) return@Box
    fun choose(choice: () -> Unit) {
        // A menu on its way out does nothing.
        if (!isOpen) return
        isOpen = false
        choice()
    }
    val below = with(LocalDensity.current) { (SignHeight + Space.xs).roundToPx() }
    Popup(Alignment.TopEnd, IntOffset(0, below), { isOpen = false }, PopupProperties(focusable = isOpen)) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier.growsFrom(Alignment.TopEnd, DpSize(SignHeight, SignHeight), 24.dp) { part.value }
                .width(IntrinsicSize.Max).widthIn(min = 200.dp).shadow(6.dp, shape)
                .background(LocalPageColors.current.card, shape).padding(vertical = 6.dp),
        ) {
            if (onExport != null) MenuRow(stringResource(R.string.export_gpx)) { choose(onExport) }
            if (onDelete != null) MenuRow(stringResource(R.string.delete_trek)) { choose(onDelete) }
        }
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().clickable(null, indication = null, role = Role.Button, onClick = onClick)
        .heightIn(min = 54.dp).padding(horizontal = Space.l, vertical = Space.s),
    Alignment.CenterStart,
) { Text(text, color = LocalPageColors.current.content, style = MaterialTheme.typography.bodyLarge) }
