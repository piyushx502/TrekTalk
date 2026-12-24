package com.trektalk.squad.view.components

import android.content.ActivityNotFoundException
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.screens.SquadActions

/** What lies over the details. */
private enum class DetailsPart { Invite, Look, Leave }

/**
 * The details of a squad and everything that opens from them. All of it survives a turn of the phone. If the squad is
 * gone, because this phone left it or was removed, the sheet sinks by itself.
 */
@Composable
internal fun DetailsSheet(
    roomId: String, state: SquadState, playing: TalkId?, ownBattery: Int?, news: SquadNews, actions: SquadActions,
    now: () -> Long, sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    var part by rememberSaveable { mutableStateOf<DetailsPart?>(null) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val current = state.squad(roomId)
    // What is shown while the sheet sinks.
    val last = remember { Ref<SquadSummary>() }
    if (current != null) last.value = current
    val squad = last.value
    if (squad == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val open: (DetailsPart) -> Unit = {
        news.clear()
        part = it
    }
    SquadSheet(
        news, onClose,
        head = {
            val canLook = squad.role.isInCharge && squad.link != LinkState.SquadGone
            DetailsHead(
                squad, now, if (canLook) ({ open(DetailsPart.Look) }) else null, { open(DetailsPart.Invite) },
                sosButton,
            )
        },
    ) { close ->
        LaunchedEffect(current == null) { if (current == null) close {} }
        val ways = DetailsWays(
            onAccept = { actions.onAccept(roomId, it) }, onDecline = { actions.onDecline(roomId, it) },
            onPerson = {
                news.clear()
                personId = it.userId
            },
            onPlayOrStop = actions.onPlayOrStop, onMuted = { actions.onMuted(roomId, it) },
            onPinned = { actions.onPinned(roomId, it) }, onLeave = { open(DetailsPart.Leave) },
        )
        DetailsContent(squad, Me(state.name, ownBattery), playing, state.isBusy, now, ways)
    }
    if (current == null) return
    val isGone = current.link == LinkState.SquadGone
    val closePart = { part = null }
    when (part) {
        DetailsPart.Invite -> if (!isGone) InviteSheet(current, news, actions, sosButton, closePart)
        DetailsPart.Look -> if (!isGone) LookSheet(current, state.isBusy, news, actions, sosButton, closePart)
        DetailsPart.Leave -> LeaveSheet(current, state.trekSquad?.roomId == roomId, news, actions, sosButton, closePart)
        null -> Unit
    }
    // Somebody may be gone, or this phone may have lost its role, while the sheet is open.
    val person = personId?.let { id -> current.members.find { it.userId == id && current.mayChange(it) && !isGone } }
    if (person != null) {
        PersonSheet(person, current.role, state.isBusy, news, actions, sosButton) { personId = null }
    }
}

@Composable
internal fun InviteSheet(
    squad: SquadSummary, news: SquadNews, actions: SquadActions, sosButton: @Composable (Modifier) -> Unit,
    onClose: () -> Unit,
) = SquadSheet(
    news, onClose,
    head = {
        val title = stringResource(R.string.squad_invite_to, squad.name())
        SheetHead(title, sosButton, stringResource(R.string.squad_invite_scan))
    },
) { close -> InviteContent(squad.invite, actions.onShareInvite, onDone = { close {} }) }

/** The choice of the photo and the work on it stand outside of the sheet, so that they survive a turn of the phone. */
@Composable
private fun LookSheet(
    squad: SquadSummary, isBusy: Boolean, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    val draft = rememberLookDraft(squad.look)
    val context = LocalContext.current
    var chosen by rememberSaveable { mutableStateOf<Uri?>(null) }
    var isPhotoBad by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) {
            isPhotoBad = false
            chosen = it
        }
    }
    LaunchedEffect(chosen) {
        val photo = chosen ?: return@LaunchedEffect
        val small = smallPicture(ImageDecoder.createSource(context.contentResolver, photo))
        if (small != null) draft.photo = small
        isPhotoBad = small == null
        chosen = null
    }
    SquadSheet(
        news, onClose,
        head = { SheetHead(stringResource(R.string.squad_look), sosButton, stringResource(R.string.squad_look_text)) },
    ) { close ->
        LaunchedEffect(news.savedLook) { if (news.savedLook == squad.roomId) close {} }
        LookContent(
            squad.name(), squad.look, draft, isBusy || chosen != null, isPhotoBad,
            onPhoto = {
                try {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (_: ActivityNotFoundException) {
                    isPhotoBad = true
                }
            },
            onSave = { actions.onLook(squad.roomId, draft.name.trim(), draft.color, draft.change) },
        )
    }
}

@Composable
private fun LeaveSheet(
    squad: SquadSummary, isOnTrek: Boolean, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) = SquadSheet(
    news, onClose,
    head = { SheetHead(stringResource(R.string.squad_leave_question, squad.name()), sosButton) },
) { close ->
    val texts = listOfNotNull(
        if (isOnTrek) stringResource(R.string.squad_leave_trek) else null, stringResource(R.string.squad_leave_text),
    )
    SureContent(
        texts, stringResource(R.string.squad_leave), onCancel = { close {} },
        onConfirm = { close { actions.onLeave(squad.roomId) } },
    )
}

@Composable
private fun PersonSheet(
    person: Member, ownRole: Role, isBusy: Boolean, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    var isRemoving by rememberSaveable { mutableStateOf(false) }
    SquadSheet(
        news, onClose,
        head = {
            val title = if (isRemoving) stringResource(R.string.squad_remove_question, person.name) else person.name
            SheetHead(title, sosButton)
        },
    ) { close ->
        if (isRemoving) {
            SureContent(
                listOf(stringResource(R.string.squad_remove_text)), stringResource(R.string.squad_remove),
                onCancel = { close {} }, onConfirm = { close { actions.onRemove(person) } },
            )
        } else {
            PersonContent(
                person, ownRole, isBusy, onSetAdmin = { isAdmin -> close { actions.onSetAdmin(person, isAdmin) } },
                onRemove = { isRemoving = true },
            )
        }
    }
}
