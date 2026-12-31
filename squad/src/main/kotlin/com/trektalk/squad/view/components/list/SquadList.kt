package com.trektalk.squad.view.components.list

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.ChatListState
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.details.MuteRow
import com.trektalk.squad.view.components.details.PinRow
import com.trektalk.squad.view.components.photos.name

/** Something without a height would not count as being in sight. */
private val TopEdge = 1.dp

/** The plus button, and the room around it. The end of the list stays free for it, so it never covers the last row. */
private val AddSize = 64.dp
private val AddRoom = AddSize + Space.l * 2

/** What can be done with the list. */
internal class ListWays(
    val onOpen: (roomId: String, row: LayoutCoordinates?) -> Unit,
    /** A row was held. */
    val onOptions: (roomId: String, row: LayoutCoordinates?) -> Unit,
    val onSearch: () -> Unit,
    val onTakeBack: () -> Unit,
    val onAdd: () -> Unit,
    /** The row is on its way as a page. */
    val isHidden: (roomId: String) -> Boolean,
)

/**
 * The search, the request that waits, and all squads: that of the trek first, then as [state] orders them. Over them
 * lies the plus button. [now] is read as late as possible.
 */
@Composable
internal fun SquadList(
    state: SquadState, chats: ChatListState, left: List<LeftChat>, list: LazyListState, now: () -> Long,
    ways: ListWays,
) {
    LazyColumn(
        Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = AddRoom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The list keeps the first thing in sight in its place. New things come below this one, so they are seen.
        item("top", contentType = "top") { Spacer(Modifier.height(TopEdge)) }
        item("search", contentType = "search") {
            SearchPill(
                ways.onSearch,
                flowItem().widthIn(max = MaxWidth.list).padding(start = Space.l, end = Space.l, bottom = Space.m),
            )
        }
        val recordingIn = state.squad(chats.recordingIn)
        if (recordingIn != null) {
            item("recording", contentType = "strip") {
                LeadStrip(
                    stringResource(R.string.chat_recording_waits, recordingIn.name()),
                    { ways.onOpen(recordingIn.roomId, null) },
                    flowItem().padding(bottom = Space.s),
                )
            }
        }
        waitingRequest(state, list, ways.onTakeBack)
        squadRows(state, chats, now, ways)
        items(left, { "left ${it.roomId}" }, { "left" }) { chat ->
            LeftRow(
                chat,
                flowItem(Modifier.widthIn(max = MaxWidth.list))
                    .tappable(stringResource(R.string.squad_open_chat)) { ways.onOpen(chat.roomId, null) },
            )
        }
    }
    Box(Modifier.widthIn(max = MaxWidth.list).fillMaxSize(), Alignment.BottomEnd) {
        AddButton(ways.onAdd, Modifier.padding(Space.l))
    }
}

private fun LazyListScope.waitingRequest(state: SquadState, list: LazyListState, onTakeBack: () -> Unit) {
    val number = state.waitingNumber ?: return
    card(list, "waiting", padding = PaddingValues(14.dp), glides = true) {
        WaitingFace(number, state.isBusy, onTakeBack)
    }
    if (state.squads.isEmpty()) {
        plain("waiting hint", glides = true) {
            QuietText(stringResource(R.string.squad_waiting_hint), Modifier.padding(vertical = Space.xs))
        }
    }
}

private fun LazyListScope.squadRows(
    state: SquadState, chats: ChatListState, now: () -> Long, ways: ListWays,
) = itemsIndexed(state.squads, { _, squad -> "squad ${squad.roomId}" }, { _, _ -> "squad" }) { index, squad ->
    // The chat grows out of it.
    val place = remember { Ref<LayoutCoordinates>() }
    val isOnTrek = squad.roomId == state.trekSquad?.roomId
    SquadRow(
        squad, chats.previews[squad.roomId], isOnTrek, state.isOffline, now,
        flowItem(Modifier.widthIn(max = MaxWidth.list)).onPlaced { place.value = it }
            .graphicsLayer { alpha = if (ways.isHidden(squad.roomId)) 0f else 1f }
            .combinedClickable(
                null, indication = null, onClickLabel = stringResource(R.string.squad_open_chat),
                role = Role.Button, onLongClickLabel = stringResource(R.string.squad_row_options),
                onLongClick = { ways.onOptions(squad.roomId, place.value) },
                onClick = { ways.onOpen(squad.roomId, place.value) },
            ),
        hasLine = !isOnTrek && index < state.squads.lastIndex,
    )
}

/** The chat of a squad that this phone was removed from. It can be read until the user has chosen. */
@Composable
private fun LeftRow(chat: LeftChat, modifier: Modifier) {
    val name = chat.name()
    ListRow(name, 0, null, modifier) {
        MainText(
            name, style = MaterialTheme.typography.titleMedium, maxLines = if (isTextLarge()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        QuietText(
            stringResource(R.string.squad_left_line), style = MaterialTheme.typography.bodyMedium, maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** At the bottom right, as in every chat app. */
@Composable
private fun AddButton(onAdd: () -> Unit, modifier: Modifier) {
    val bar = LocalBarColors.current
    ChatKey(
        DesignR.drawable.ic_add, stringResource(R.string.squad_add), onAdd, modifier, size = AddSize,
        ground = bar.mark, sign = bar.onMark,
    )
}

/** What a held row offers. Both are in the details too. */
@Composable
internal fun RowOptions(squad: SquadSummary, onPinned: (Boolean) -> Unit, onMuted: (Boolean) -> Unit) = SheetCard {
    PinRow(squad, onPinned)
    MuteRow(squad, onMuted)
}
