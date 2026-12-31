package com.trektalk.squad.view.screens

import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.presentation.squad.SquadViewModel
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
    val onProblem: (String) -> Unit = {},
    /** The squad whose details are open, or null. */
    val onDetails: (String?) -> Unit = {},
    /** What is searched for in the chats. */
    val onSearch: (String) -> Unit = {},
)

internal fun actionsOf(
    viewModel: SquadViewModel, news: SquadNews, onShareInvite: (String) -> Unit,
    onMessage: (String) -> Unit, onDetails: (String?) -> Unit = {}, onSearch: (String) -> Unit = {},
): SquadActions {
    /** A new try takes away what the sheets still say about the last one. */
    fun newTry(action: () -> Unit) {
        news.clear()
        action()
    }
    return SquadActions(
        onName = viewModel::setName,
        onCreate = { name, color -> newTry { viewModel.create(name, color) } },
        onInviteText = { newTry { viewModel.offerInvite(it) } },
        onShareInvite = onShareInvite,
        onCancelRequest = viewModel::cancelRequest,
        onAccept = { roomId, request -> newTry { viewModel.accept(roomId, request) } },
        onDecline = { roomId, request -> newTry { viewModel.decline(roomId, request) } },
        onRemove = { newTry { viewModel.remove(it) } },
        onSetAdmin = { member, isAdmin -> newTry { viewModel.setAdmin(member, isAdmin) } },
        onLook = { roomId, name, color, picture -> newTry { viewModel.setLook(roomId, name, color, picture) } },
        onMuted = viewModel::setMuted,
        onPinned = viewModel::setPinned,
        onLeave = viewModel::leave,
        onProblem = { if (!news.tell(it)) onMessage(it) },
        onDetails = onDetails,
        onSearch = onSearch,
    )
}
