package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.details.OwnNameField
import com.trektalk.squad.view.components.details.rememberOwnName

/** Asks before a request is sent. [onAsk] gets this phone's own name only if it was missing until now. */
@Composable
internal fun OfferedInvite(
    state: SquadState, onAsk: (ownName: String?) -> Unit, onDecline: () -> Unit,
    sosButton: @Composable (Modifier) -> Unit,
) {
    // Closing the sheet is a no, unless the request is on its way. If that did not work, the sheet comes back and asks
    // again, and then a no is a no.
    var isAsking by remember { mutableStateOf(false) }
    PageSheet(null, { if (!isAsking) onDecline() }, sosButton) { close ->
        SheetHead(stringResource(R.string.squad_ask_question))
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
    val ownName = rememberOwnName(needsOwnName)
    SheetText(stringResource(R.string.squad_ask_text), Modifier.padding(top = Space.s))
    if (isWaiting) SheetText(stringResource(R.string.squad_ask_replaces), Modifier.padding(top = Space.s))
    OwnNameField(ownName, Modifier.padding(top = Space.l))
    Answers(
        Answer(stringResource(DesignR.string.cancel), onClick = onCancel),
        Answer(stringResource(R.string.squad_ask)) { if (ownName.isReady()) onAsk(ownName.new) },
        Modifier.padding(top = Space.l), enabled = !isBusy,
    )
}

@Composable
internal fun NoticeSheet(
    notice: SquadNotice, onSeen: () -> Unit, sosButton: @Composable (Modifier) -> Unit,
) = PageSheet(null, onSeen, sosButton) { close ->
    SheetHead(stringResource(R.string.squad_notice_title))
    NoticeContent(notice) { close {} }
}

@Composable
internal fun NoticeContent(notice: SquadNotice, onDone: () -> Unit) {
    MainText(
        noticeText(notice), Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s),
        style = MaterialTheme.typography.bodyLarge,
    )
    PillButton(stringResource(DesignR.string.ok), onDone, Modifier.padding(top = Space.l).fillMaxWidth())
}

@Composable
private fun noticeText(notice: SquadNotice): String = when (notice.notice) {
    Notice.Removed ->
        aboutSquad(notice.squad, R.string.squad_notice_removed, R.string.squad_notice_removed_unknown)

    Notice.SafeNotTold ->
        aboutSquad(notice.squad, R.string.squad_notice_not_told, R.string.squad_notice_not_told_unknown)

    Notice.Declined -> stringResource(R.string.squad_notice_declined)
    Notice.RequestExpired -> stringResource(R.string.squad_notice_expired)
    Notice.RequestedSquadGone -> stringResource(R.string.squad_notice_gone)
}

/** The text with the name of the [squad] in it, or the one for a squad whose name is not known. */
@Composable
private fun aboutSquad(squad: String?, @StringRes named: Int, @StringRes unknown: Int): String =
    if (squad == null) stringResource(unknown) else stringResource(named, squad)
