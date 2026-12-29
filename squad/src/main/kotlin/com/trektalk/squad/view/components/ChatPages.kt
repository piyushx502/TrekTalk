package com.trektalk.squad.view.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalResources
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.key
import com.trektalk.squad.R

/** What can be done with photos and places in a chat. */
internal class PhotoActions(
    val pictures: PhotoPictures = PhotoPictures(),
    /** With the words and the ID of the draft. */
    val onSendPhotos: suspend (List<OutgoingPhoto>, String, String) -> PhotosSent =
        { _, _, _ -> PhotosSent(emptyList()) },
    val onSendPlace: suspend (FoundPlace, String, String) -> PlaceSent = { _, _, _ -> PlaceSent.Sent },
    val onLoad: (MessageId) -> Unit = {},
    /** Puts one into the album of the squad with this name. Null where there is no gallery. */
    val onSave: (suspend (ChatEntry.Message, squad: String) -> Boolean?)? = null,
    /** Where this phone is, to tell how far away a place is. */
    val findPlace: suspend () -> PlaceFinder.Result = { PlaceFinder.Result.NotFound },
)

/** What a chat shows of photos and places apart from its messages. */
internal class ChatPhotos(
    val actions: PhotoActions = PhotoActions(),
    val saving: SaveWays = SaveWays(),
    val search: PlaceSearch = PlaceSearch(),
    /** Photos that are deleted soon. Null if there are none, or if a notification tells it. */
    val soon: ExpiringPhotos? = null,
    /** This phone was removed from the squad, but its chat can still be read. */
    val left: LeftChat? = null,
    val isLeftKnown: Boolean = true,
)

/** What lies over the chat: the photos that will be sent, or one photo or place. */
internal sealed interface ChatPage {
    data object Sending : ChatPage
    data class Of(val message: ChatEntry.Message) : ChatPage
}

/** One that was deleted for everybody meanwhile has no page any more. */
internal fun chatPage(draft: PhotoDraft, open: ChatEntry.Message?): ChatPage? = when {
    draft.isOpen -> ChatPage.Sending
    open?.body is ChatBody.Photo || open?.body is ChatBody.Place -> ChatPage.Of(open)
    else -> null
}

/** The pages over a chat, one at a time. [onReply] is null if nobody can write here any more. */
@Composable
internal fun ChatPages(
    page: ChatPage?, drafts: ChatDrafts, squad: String, actions: PhotoActions, now: () -> Long, onAdd: () -> Unit,
    onSave: (suspend (ChatEntry.Message) -> Boolean)?, onReply: ((MessageId) -> Unit)?, onClose: () -> Unit,
    /** Where the bubble of a message is, so that its page can grow out of it. */
    from: (MessageId) -> Rect? = { null },
) {
    val close = { if (page == ChatPage.Sending) drafts.dropPhotos() else onClose() }
    OverChat(
        page, { if (it is ChatPage.Of) it.message.id.key() else "sending" }, close,
        isRising = { it == ChatPage.Sending }, from = { (it as? ChatPage.Of)?.let { of -> from(of.message.id) } },
    ) { shown ->
        when (shown) {
            ChatPage.Sending -> SendPhotosPage(
                drafts.photos, squad, drafts::takeOut, onAdd, close,
                onSend = { drafts.sendPhotos(actions.onSendPhotos) },
            )

            is ChatPage.Of -> if (shown.message.body is ChatBody.Photo) {
                PhotoPageContent(shown.message, now, PhotoWays(onSave, onReply, close))
            } else {
                PlacePage(shown.message, now, actions.findPlace, close)
            }
        }
    }
}

/** Says what became of chosen photos, also if that happened while another page was open. */
@Composable
internal fun TellDraftNews(drafts: ChatDrafts, onMessage: (String) -> Unit) {
    val resources by rememberUpdatedState(LocalResources.current)
    val tell by rememberUpdatedState(onMessage)
    val news = drafts.news
    LaunchedEffect(drafts, news) {
        val words = when (news) {
            null -> return@LaunchedEffect

            is DraftNews.NoneReadable -> resources.getQuantityString(R.plurals.chat_photos_none_readable, news.count)

            is DraftNews.NotSent -> resources.getQuantityString(
                R.plurals.chat_photos_refused, news.numbers.size, news.numbers.joinToString(),
            )

            DraftNews.NotInSquad -> resources.getString(R.string.chat_not_in_squad)
        }
        drafts.news = null
        tell(words)
    }
}

/** Leads to photos that would be lost, and to the question about a chat that is only here for reading. */
@Composable
internal fun PhotoSheets(
    part: ChatPart?, roomId: String, squad: String, photos: ChatPhotos, drafts: ChatDrafts, news: SquadNews,
    now: () -> Long, sources: PhotoSources, onPart: (ChatPart?) -> Unit, onMessage: (String) -> Unit,
    sosButton: @Composable (Modifier) -> Unit,
) {
    val onClose = { onPart(null) }
    when (part) {
        ChatPart.Add -> SquadSheet(news, onClose, sosButton, head = { AddToChatHead() }) { close ->
            AddToChatContent(
                onCamera = { close(sources.onCamera) }, onPhotos = { close(sources.onGallery) },
                onPlace = { close { onPart(ChatPart.MyPlace) } },
            )
        }

        ChatPart.MyPlace -> MyPlaceSheet(
            news, photos.search, drafts, sosButton, photos.actions.onSendPlace, onMessage, onClose,
        )

        ChatPart.SavePhotos -> SoonDeletedSheet(roomId, squad, news, photos.saving, now, sosButton, onClose)

        ChatPart.Left -> if (photos.left != null) {
            LeftChatSheet(photos.left, news, photos.saving, onMessage, sosButton, onClose)
        } else {
            LaunchedEffect(photos.isLeftKnown) { if (photos.isLeftKnown) onClose() }
        }

        else -> Unit
    }
}
