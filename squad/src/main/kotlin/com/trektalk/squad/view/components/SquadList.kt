package com.trektalk.squad.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.card
import com.trektalk.design.components.flowItem
import com.trektalk.design.components.plain
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.ChatListState
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R

/** Something without a height would not count as being in sight. */
private val TopEdge = 1.dp

/** The plus button, and the room around it. The end of the list stays free for it, so it never covers the last row. */
private val AddSize = 64.dp
internal val AddRoom = AddSize + Space.l * 2

/**
 * The search, the request that waits, and all squads: that of the trek first, then as [state] orders them. [now] is
 * read as late as possible. [place] tells where a row is, because the chat grows out of it.
 */
@Composable
internal fun SquadList(
    state: SquadState, chats: ChatListState, isOffline: Boolean, list: LazyListState, now: () -> Long,
    ways: ListWays, left: List<LeftChat> = emptyList(),
) = LazyColumn(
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
    val waitingNumber = state.waitingNumber
    if (waitingNumber != null) {
        card(list, "waiting", padding = PaddingValues(14.dp), glides = true) {
            WaitingFace(waitingNumber, state.isBusy, ways.onTakeBack)
        }
        if (state.squads.isEmpty()) {
            plain("waiting hint", glides = true) {
                Text(
                    stringResource(R.string.squad_waiting_hint), Modifier.padding(vertical = Space.xs),
                    LocalPageColors.current.quiet, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    val trekRoomId = state.trekSquad?.roomId
    itemsIndexed(state.squads, { _, squad -> "squad ${squad.roomId}" }, { _, _ -> "squad" }) { index, squad ->
        val place = remember { Ref<LayoutCoordinates>() }
        val isOnTrek = squad.roomId == trekRoomId
        SquadRow(
            squad, chats.previews[squad.roomId], isOnTrek, isOffline, now,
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
    items(left, { "left ${it.roomId}" }, { "left" }) { chat ->
        LeftRow(
            chat,
            flowItem(Modifier.widthIn(max = MaxWidth.list)).clickable(
                null, indication = null, onClickLabel = stringResource(R.string.squad_open_chat), role = Role.Button,
                onClick = { ways.onOpen(chat.roomId, null) },
            ),
        )
    }
}

/** The chat of a squad that this phone was removed from. It can be read until the user has chosen. */
@Composable
internal fun LeftRow(chat: LeftChat, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().heightIn(min = RowHeight).padding(horizontal = RowSide, vertical = Space.m),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val name = chat.name()
    SquadTile(name, 0, null, size = 56.dp, radius = 17.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(
            name, color = page.content, maxLines = if (isTextLarge()) 2 else 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(R.string.squad_left_line), color = page.quiet, maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** What can be done with the list. */
internal class ListWays(
    val onOpen: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    /** A row was held. */
    val onOptions: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    val onSearch: () -> Unit = {},
    val onTakeBack: () -> Unit = {},
    /** The row is on its way as a page. */
    val isHidden: (String) -> Boolean = { false },
)

/** At the bottom right, as in every chat app. */
@Composable
internal fun AddButton(onAdd: () -> Unit, modifier: Modifier = Modifier) {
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
