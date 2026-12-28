package com.trektalk.sos.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.sos.ContactText
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.R
import com.trektalk.sos.view.util.clockTime

/** What became of the text to the emergency contact. "Sent" means only that the phone company took it. */
@Composable
internal fun textWords(status: TextStatus, texts: List<ContactText>): String =
    if (texts.size > 1) severalWords(status, texts) else textWords(status)

@Composable
private fun severalWords(status: TextStatus, texts: List<ContactText>): String = when (status) {
    TextStatus.ByHand -> stringResource(R.string.texts_are_ready)
    is TextStatus.Sending -> stringResource(R.string.texts_sending)
    TextStatus.Trying -> stringResource(R.string.texts_trying)
    TextStatus.Failed -> stringResource(R.string.texts_failed)
    TextStatus.Unknown -> stringResource(R.string.texts_unknown)
    is TextStatus.Sent ->
        stringResource(R.string.texts_sent, texts.count { it.status is TextStatus.Sent }, texts.size)
}

@Composable
internal fun textWords(status: TextStatus): String = when (status) {
    TextStatus.ByHand -> stringResource(R.string.text_is_ready)
    is TextStatus.Sending -> stringResource(R.string.text_sending)
    TextStatus.Trying -> stringResource(R.string.text_trying)
    TextStatus.Failed -> stringResource(R.string.text_failed)
    TextStatus.Unknown -> stringResource(R.string.text_unknown)
    is TextStatus.Sent -> stringResource(
        if (status.hasPosition) R.string.text_sent else R.string.text_sent_no_position,
        LocalContext.current.clockTime(status.at),
    )
}

internal val TextStatus.isProblem: Boolean
    get() = this == TextStatus.Trying || this == TextStatus.Failed || this == TextStatus.Unknown

/** Whether the user can do better than the app: a text that did not go out, or went without the position. */
internal val SosState.offersText: Boolean
    get() = offers(text)

internal fun SosState.offers(status: TextStatus): Boolean = when (status) {
    is TextStatus.Sending -> status.isSlow
    is TextStatus.Sent -> !status.hasPosition && whereabouts.position != null
    else -> true
}

/** It is read out when it changes, but never over how far the SOS got in the squads. */
@Composable
internal fun TextLine(status: TextStatus, texts: List<ContactText> = emptyList()) {
    val page = LocalPageColors.current
    val isProblem = status.isProblem
    val color = if (isProblem) MaterialTheme.colorScheme.error else page.content
    val icon = when {
        isProblem -> DesignR.drawable.ic_warning
        status is TextStatus.Sent -> DesignR.drawable.ic_check
        else -> DesignR.drawable.ic_sms
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), color)
        Text(
            textWords(status, texts), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, color,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** Keeps the room of a key that is not there, so that no other key comes under the finger in its place. */
@Composable
internal fun RoomOf(key: @Composable () -> Unit) =
    Box(Modifier.clearAndSetSemantics { }.drawWithContent { }) { key() }
