package com.trektalk.trek.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.Key
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.push.PushState
import com.trektalk.trek.R

/** Shown before a trek, with the number of things to fix. */
@Composable
fun TrekCheckButton(push: PushState, onClick: () -> Unit) =
    TrekCheckKey(rememberChecks(push).count { !it.isReady }, onClick)

/** A key as long as something is [open]. Once all is ready it lies flat, because nobody needs to press it. */
@Composable
internal fun TrekCheckKey(open: Int, onClick: () -> Unit) {
    val width = Modifier.widthIn(max = MaxWidth.action).fillMaxWidth()
    if (open == 0) {
        Row(
            width.clickable(role = Role.Button, onClick = onClick).heightIn(min = TouchSize.least),
            Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
        ) { Content(DesignR.drawable.ic_check, stringResource(R.string.trek_check_ready), isProblem = false) }
    } else {
        Key(onClick, width) {
            Content(DesignR.drawable.ic_warning, stringResource(R.string.trek_check_open, open), isProblem = true)
        }
    }
}

@Composable
private fun RowScope.Content(icon: Int, text: String, isProblem: Boolean) {
    val tint = if (isProblem) MaterialTheme.colorScheme.error else LocalContentColor.current
    Icon(painterResource(icon), null, tint = tint)
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    Chevron()
}
