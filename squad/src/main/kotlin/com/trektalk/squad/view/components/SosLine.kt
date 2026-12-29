package com.trektalk.squad.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.agoText
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.squad.R

private val LineShape = RoundedCornerShape(22.dp)

@Composable
internal fun ChatEntry.Sos.text(): String {
    val who = name?.ifBlank { stringResource(DesignR.string.someone) }
    return if (endedAt == null) {
        about(who, DesignR.string.needs_help, R.string.chat_sos_you)
    } else {
        about(who, R.string.chat_sos_safe, R.string.chat_sos_you_safe)
    }
}

@Composable
private fun ChatEntry.Sos.times(now: () -> Long): String {
    val end = endedAt
    return when {
        end != null -> stringResource(R.string.chat_sos_over, clockText(time), clockText(end))

        // The own phone has nothing to hear from itself.
        name == null -> stringResource(R.string.chat_sos_since, clockText(time))

        else -> stringResource(
            R.string.chat_sos_last_sign, clockText(time), agoText((now() - lastSign).coerceAtLeast(0)),
        )
    }
}

/** Who needs help, in the red of everything about an SOS. It loses that only when the person is safe. */
@Composable
internal fun SosLine(sos: ChatEntry.Sos, now: () -> Long, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val isOn = sos.endedAt == null
    val ink = if (isOn) Color.White else page.content
    val opens = if (sos.canOpen) {
        Modifier.clickable(
            null, indication = null, onClickLabel = stringResource(R.string.chat_sos_open), role = Role.Button,
            onClick = onOpen,
        )
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    val edge = if (isOn && page.sosOutline.isSpecified) {
        Modifier.border(1.dp, page.sosOutline, LineShape)
    } else {
        Modifier
    }
    Row(
        modifier.then(opens).background(if (isOn) SosRed else page.card, LineShape).then(edge)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 11.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val sign = if (isOn) DesignR.drawable.ic_warning else DesignR.drawable.ic_check
        Icon(painterResource(sign), null, Modifier.size(26.dp), tint = ink)
        Column(Modifier.weight(1f)) {
            Text(sos.text(), color = ink, style = type.titleMedium)
            Text(sos.times(now), color = if (isOn) ink else page.quiet, style = type.bodySmall)
        }
        if (sos.canOpen) Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(24.dp), tint = ink)
    }
}
