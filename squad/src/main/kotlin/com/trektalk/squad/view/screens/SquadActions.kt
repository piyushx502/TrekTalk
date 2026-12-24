package com.trektalk.squad.view.screens

import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.view.components.SquadNews

/** What the user can do on the Squad tab. The texts are room IDs, where nothing else is said. */
internal class SquadActions(
    val onName: (String) -> Unit = {},
    val onCreate: (name: String, color: Int) -> Unit = { _, _ -> },
    /** A scanned or pasted text that should have an invite in it. */
    val onInviteText: (String) -> Unit = {},
    val onShareInvite: (link: String) -> Unit = {},
    val onCancelRequest: () -> Unit = {},
    val onAccept: (String, JoinRequest) -> Unit = { _, _ -> },
    val onDecline: (String, JoinRequest) -> Unit = { _, _ -> },
    val onRemove: (Member) -> Unit = {},
    val onSetAdmin: (Member, isAdmin: Boolean) -> Unit = { _, _ -> },
    val onLook: (String, name: String, color: Int, PictureChange) -> Unit = { _, _, _, _ -> },
    val onMuted: (String, Boolean) -> Unit = { _, _ -> },
    val onPinned: (String, Boolean) -> Unit = { _, _ -> },
    val onLeave: (String) -> Unit = {},
    val onPlayOrStop: (MissedTalk) -> Unit = {},
    val onProblem: (String) -> Unit = {},
    /** The squad whose details are open, or null. */
    val onDetails: (String?) -> Unit = {},
)

/** A new try takes away what the sheets still say about the last one. */
internal fun actionsOf(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, news: SquadNews, onShareInvite: (String) -> Unit,
    onMessage: (String) -> Unit, onDetails: (String?) -> Unit,
) = SquadActions(
    onName = viewModel::setName,
    onCreate = { name, color ->
        news.clear()
        viewModel.create(name, color)
    },
    onInviteText = {
        news.clear()
        viewModel.offerInvite(it)
    },
    onShareInvite = onShareInvite,
    onCancelRequest = viewModel::cancelRequest,
    onAccept = { roomId, request ->
        news.clear()
        viewModel.accept(roomId, request)
    },
    onDecline = { roomId, request ->
        news.clear()
        viewModel.decline(roomId, request)
    },
    onRemove = {
        news.clear()
        viewModel.remove(it)
    },
    onSetAdmin = { member, isAdmin ->
        news.clear()
        viewModel.setAdmin(member, isAdmin)
    },
    onLook = { roomId, name, color, picture ->
        news.clear()
        viewModel.setLook(roomId, name, color, picture)
    },
    onMuted = viewModel::setMuted,
    onPinned = viewModel::setPinned,
    onLeave = viewModel::leave,
    onPlayOrStop = voiceViewModel::playOrStop,
    onProblem = { if (!news.tell(it)) onMessage(it) },
    onDetails = onDetails,
)
