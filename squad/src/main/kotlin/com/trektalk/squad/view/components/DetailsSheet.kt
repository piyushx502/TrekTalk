package com.trektalk.squad.view.components

import android.content.ActivityNotFoundException
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.add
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
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.screens.SquadActions
import kotlinx.coroutines.launch

/** What lies over the details. */
private enum class DetailsPart { Invite, Look, Leave }

/**
 * The details of a squad and everything that opens from them. All of it survives a turn of the phone. If the squad is
 * gone, because this phone left it or was removed, the sheet sinks by itself. After a restart it waits for the squads.
 */
@Composable
internal fun DetailsSheet(
    roomId: String, state: SquadState, ownBattery: Int?, news: SquadNews, actions: SquadActions,
    now: () -> Long, sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit, saving: SaveWays = SaveWays(),
    onMessage: (String) -> Unit = {},
) {
    var part by rememberSaveable { mutableStateOf<DetailsPart?>(null) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val current = state.squad(roomId)
    // What is shown while the sheet sinks.
    val last = remember { Ref<SquadSummary>() }
    if (current != null) last.value = current
    val squad = last.value
    if (squad == null) {
        LaunchedEffect(state.isKnown) { if (state.isKnown) onClose() }
        return
    }
    val open: (DetailsPart) -> Unit = {
        news.clear()
        part = it
    }
    SquadSheet(
        news, onClose, sosButton,
        head = {
            val canLook = squad.role.isInCharge && squad.link != LinkState.SquadGone
            DetailsHead(squad, now, if (canLook) ({ open(DetailsPart.Look) }) else null, { open(DetailsPart.Invite) })
        },
    ) { close ->
        val isOver = state.isKnown && current == null
        LaunchedEffect(isOver) { if (isOver) close {} }
        val ways = DetailsWays(
            onAccept = { actions.onAccept(roomId, it) }, onDecline = { actions.onDecline(roomId, it) },
            onPerson = {
                news.clear()
                personId = it.userId
            },
            onMuted = { actions.onMuted(roomId, it) }, onPinned = { actions.onPinned(roomId, it) },
            onLeave = { open(DetailsPart.Leave) },
        )
        DetailsContent(
            squad, Me(state.name, ownBattery, state.ownPicture), positionText(state, roomId), state.isBusy, now, ways,
        )
    }
    if (current == null) return
    val isGone = current.link == LinkState.SquadGone
    val closePart = { part = null }
    when (part) {
        DetailsPart.Invite -> if (!isGone) InviteSheet(current, news, actions, sosButton, closePart)
        DetailsPart.Look -> if (!isGone) LookSheet(current, state.isBusy, news, actions, sosButton, closePart)
        DetailsPart.Leave -> LeaveSheet(current, state, news, actions, saving, onMessage, sosButton, closePart)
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
    news, onClose, sosButton,
    head = {
        val title = stringResource(R.string.squad_invite_to, squad.name())
        SheetHead(title, stringResource(R.string.squad_invite_scan))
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
        news, onClose, sosButton,
        head = { SheetHead(stringResource(R.string.squad_look), stringResource(R.string.squad_look_text)) },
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
    squad: SquadSummary, state: SquadState, news: SquadNews, actions: SquadActions, saving: SaveWays,
    onMessage: (String) -> Unit, sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    // Nobody may leave before the app knows what would be lost.
    val photos = saving.photosOf(squad.roomId) ?: return
    val name = squad.name()
    SquadSheet(
        news,
        {
            saving.close()
            onClose()
        },
        sosButton, head = { SheetHead(stringResource(R.string.squad_leave_question, name)) },
    ) { close ->
        val leave = { close { actions.onLeave(squad.roomId) } }
        if (photos.isEmpty() && saving.state.result == null) {
            SureContent(
                leaveTexts(squad, state), stringResource(R.string.squad_leave), onCancel = { close {} },
                onConfirm = leave,
            )
        } else {
            LeavePhotosContent(
                leaveTexts(squad, state), photos, saving.state, name, { saving.photo(squad.roomId, it) },
                { saving.saveAll(name) }, leave, { close {} }, onMessage,
            )
        }
    }
}

/** Only what is true for this squad. */
@Composable
internal fun leaveTexts(squad: SquadSummary, state: SquadState): List<String> = buildList {
    if (squad.link == LinkState.SquadGone) {
        add(stringResource(R.string.squad_leave_gone))
        add(stringResource(R.string.squad_leave_chat))
        return@buildList
    }
    if (state.trekSquad?.roomId == squad.roomId) add(stringResource(R.string.squad_leave_trek))
    add(stringResource(R.string.squad_leave_text))
    add(stringResource(R.string.squad_leave_chat))
    if (state.squads.size > 1) add(stringResource(R.string.squad_leave_others))
}

@Composable
private fun PersonSheet(
    person: Member, ownRole: Role, isBusy: Boolean, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    var isRemoving by rememberSaveable { mutableStateOf(false) }
    SquadSheet(
        news, onClose, sosButton,
        head = {
            val title = if (isRemoving) stringResource(R.string.squad_remove_question, person.name) else person.name
            SheetHead(title)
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
