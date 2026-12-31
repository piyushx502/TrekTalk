package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.trektalk.design.components.SheetHead
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.squad.R
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.SquadSheet
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.details.DetailsSheet
import com.trektalk.squad.view.components.details.InviteSheet
import com.trektalk.squad.view.components.photos.*

/** The sheets about the squad and its messages. One is open at a time, and each has the SOS button above it. */
@Composable
internal fun ChatSheets(
    data: ChatData, about: ChatSquad, open: ChatOpen, actions: ChatActions, squadActions: SquadActions,
    now: () -> Long, sosButton: @Composable (Modifier) -> Unit, onMessage: (String) -> Unit,
) {
    val news = open.news
    val squad = about.squad
    val message = rememberMessage(open.partId, data.chat.lines)
    val onClose = { open.part = null }
    when (open.part) {
        ChatPart.Details -> DetailsSheet(
            data.roomId, about.all, data.ownBattery, news, squadActions, now, sosButton, onClose, data.photos.saving,
            onMessage,
        )

        ChatPart.Trek -> ChatTrekSheet(squad, about.all, news, sosButton, onClose, actions.onJoinTrek)

        ChatPart.Invite -> if (squad != null) InviteSheet(squad, news, squadActions, sosButton, onClose)

        ChatPart.ReadBy -> if (message != null) {
            // Also after a turn of the phone.
            DisposableEffect(message.id) {
                actions.onLookAt(message.id)
                onDispose { actions.onLookAt(null) }
            }
            val title = stringResource(R.string.chat_your_message, clockText(message.time))
            TitledSheet(title, news, sosButton, onClose) {
                if (data.readBy != null) ReadContent(data.readBy, squad?.members.orEmpty(), now)
            }
        }

        ChatPart.Reactions -> if (message != null) {
            TitledSheet(stringResource(R.string.chat_reactions), news, sosButton, onClose) { close ->
                val isOver = message.reactions.isEmpty()
                LaunchedEffect(isOver) { if (isOver) close {} }
                ReactionsContent(message.reactions) { close { actions.message.onReact(message.id, null) } }
            }
        }

        ChatPart.DeleteForMe -> if (message != null) {
            DeleteSheet(message, isForAll = false, news, sosButton, onClose) {
                actions.message.onDeleteForMe(message.id)
            }
        }

        ChatPart.DeleteForAll -> if (message != null) {
            DeleteSheet(message, isForAll = true, news, sosButton, onClose) {
                actions.message.onDeleteForAll(message.id)
            }
        }

        // PhotoSheets has the others.
        else -> Unit
    }
}

@Composable
private fun TitledSheet(
    title: String, news: SquadNews, sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) = SquadSheet(news, onClose, sosButton, head = { SheetHead(title) }, content)

@Composable
private fun DeleteSheet(
    message: ChatEntry.Message, isForAll: Boolean, news: SquadNews, sosButton: @Composable (Modifier) -> Unit,
    onClose: () -> Unit, onDelete: () -> Unit,
) = TitledSheet(stringResource(deleteQuestion(message, isForAll)), news, sosButton, onClose) { close ->
    DeleteContent(message, isForAll, onCancel = { close {} }, onDelete = { close(onDelete) })
}

/** The sheets about photos and places, and the question about a chat that is only here for reading. */
@Composable
internal fun PhotoSheets(
    data: ChatData, squad: String, open: ChatOpen, drafts: ChatDrafts, sources: PhotoSources, now: () -> Long,
    sosButton: @Composable (Modifier) -> Unit, onMessage: (String) -> Unit,
) {
    val news = open.news
    val photos = data.photos
    val onClose = { open.part = null }
    when (open.part) {
        ChatPart.Add -> SquadSheet(news, onClose, sosButton, head = { AddToChatHead() }) { close ->
            AddToChatContent(
                onCamera = { close(sources.onCamera) }, onPhotos = { close(sources.onGallery) },
                onPlace = { close { open.part = ChatPart.MyPlace } },
            )
        }

        ChatPart.MyPlace -> MyPlaceSheet(
            news, photos.search, drafts, sosButton, photos.actions.onSendPlace, onMessage, onClose,
        )

        ChatPart.SavePhotos ->
            SoonDeletedSheet(data.roomId, squad, news, photos.saving, now, sosButton, onClose)

        ChatPart.Left -> if (photos.left != null) {
            LeftChatSheet(photos.left, news, photos.saving, onMessage, sosButton, onClose)
        } else {
            LaunchedEffect(photos.isLeftKnown) { if (photos.isLeftKnown) onClose() }
        }

        // ChatSheets has the others.
        else -> Unit
    }
}
