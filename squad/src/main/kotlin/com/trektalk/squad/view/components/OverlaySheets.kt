package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import kotlinx.coroutines.cancel

/** Asks before a request is sent. [onAsk] gets this phone's own name only if it was missing until now. */
@Composable
internal fun OfferedInvite(
    state: SquadState, onAsk: (ownName: String?) -> Unit, onDecline: () -> Unit,
    sosButton: @Composable (Modifier) -> Unit,
) {
    // Closing the sheet is a no, unless the request is on its way. If that did not work, the sheet comes back and asks
    // again, and then a no is a no.
    var isAsking by remember { mutableStateOf(false) }
    PageSheet(null, { if (!isAsking) onDecline() }) { close ->
        SheetHead(stringResource(R.string.squad_ask_question), sosButton)
        OfferedContent(
            needsOwnName = state.name.isBlank(), isWaiting = state.waitingNumber != null, state.isBusy,
            onAsk = {
                isAsking = true
                close {
                    onAsk(it)
                    isAsking = false
                }
            },
            onCancel = { close {} },
        )
    }
}

@Composable
internal fun OfferedContent(
    needsOwnName: Boolean, isWaiting: Boolean, isBusy: Boolean, onAsk: (ownName: String?) -> Unit,
    onCancel: () -> Unit,
) {
    val asksOwnName = rememberSaveable { needsOwnName }
    val ownName = rememberOwnName()
    SheetText(stringResource(R.string.squad_ask_text), Modifier.padding(top = Space.s))
    if (isWaiting) SheetText(stringResource(R.string.squad_ask_replaces), Modifier.padding(top = Space.s))
    if (asksOwnName) OwnNameField(ownName, Modifier.padding(top = Space.l))
    Answers(
        Answer(stringResource(DesignR.string.cancel), onClick = onCancel),
        Answer(stringResource(R.string.squad_ask)) {
            val own = if (asksOwnName) ownName.take() else null
            if (own != null || !asksOwnName) onAsk(own)
        },
        Modifier.padding(top = Space.l), enabled = !isBusy,
    )
}

@Composable
internal fun NoticeSheet(
    notice: SquadNotice, onSeen: () -> Unit, sosButton: @Composable (Modifier) -> Unit,
) = PageSheet(null, onSeen) { close ->
    SheetHead(stringResource(R.string.squad_notice_title), sosButton)
    NoticeContent(notice) { close {} }
}

@Composable
internal fun NoticeContent(notice: SquadNotice, onDone: () -> Unit) {
    Text(
        noticeText(notice), Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s),
        LocalPageColors.current.content,
        style = MaterialTheme.typography.bodyLarge,
    )
    PillButton(stringResource(DesignR.string.ok), onDone, Modifier.padding(top = Space.l).fillMaxWidth())
}

@Composable
private fun noticeText(notice: SquadNotice): String {
    val squad = notice.squad
    return when (notice.notice) {
        Notice.Removed ->
            if (squad == null) {
                stringResource(R.string.squad_notice_removed_unknown)
            } else {
                stringResource(R.string.squad_notice_removed, squad)
            }

        Notice.SafeNotTold ->
            if (squad == null) {
                stringResource(R.string.squad_notice_not_told_unknown)
            } else {
                stringResource(R.string.squad_notice_not_told, squad)
            }

        Notice.Declined -> stringResource(R.string.squad_notice_declined)
        Notice.RequestExpired -> stringResource(R.string.squad_notice_expired)
        Notice.RequestedSquadGone -> stringResource(R.string.squad_notice_gone)
    }
}
