package com.trektalk.squad.view.components.chat

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalResources
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.*
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.key
import com.trektalk.squad.R
import com.trektalk.squad.view.components.photos.*

/** What can be done with photos and places in a chat. */
internal class PhotoActions(
    val pictures: PhotoPictures,
    /** With the words and the ID of the draft. */
    val onSendPhotos: suspend (List<OutgoingPhoto>, String, String) -> PhotosSent,
    val onSendPlace: suspend (FoundPlace, String, String) -> PlaceSent,
    val onLoad: (MessageId) -> Unit,
    /** Puts one into the album of the squad with this name. Null where there is no gallery. */
    val onSave: (suspend (ChatEntry.Message, squad: String) -> Boolean?)?,
    /** Where this phone is, to tell how far away a place is. */
    val findPlace: suspend () -> PlaceFinder.Result,
)

/** What a chat shows of photos and places apart from its messages. */
internal class ChatPhotos(
    val actions: PhotoActions,
    val saving: SaveWays,
    val search: PlaceSearch,
    /** Photos that are deleted soon. Null if there are none, or if a notification tells it. */
    val soon: ExpiringPhotos?,
    /** This phone was removed from the squad, but its chat can still be read. */
    val left: LeftChat?,
    val isLeftKnown: Boolean,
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

/** The pages over a chat, one at a time. [from] is where the bubble of a message is, so that its page grows there. */
@Composable
internal fun ChatPages(
    page: ChatPage?, drafts: ChatDrafts, squad: String, actions: PhotoActions, now: () -> Long, onAdd: () -> Unit,
    ways: PhotoWays, from: (MessageId) -> Rect?,
) {
    val close = { if (page == ChatPage.Sending) drafts.dropPhotos() else ways.onClose() }
    OverChat(
        page, key = { if (it is ChatPage.Of) it.message.id.key() else "sending" }, onBack = close,
        isRising = { it == ChatPage.Sending }, from = { if (it is ChatPage.Of) from(it.message.id) else null },
    ) { shown ->
        if (shown !is ChatPage.Of) {
            SendPhotosPage(
                drafts.photos, squad, drafts::takeOut, onAdd, close,
                onSend = { drafts.sendPhotos(actions.onSendPhotos) },
            )
        } else if (shown.message.body is ChatBody.Photo) {
            PhotoPageContent(shown.message, now, PhotoWays(ways.onSave, ways.onReply, close))
        } else {
            PlacePage(shown.message, now, actions.findPlace, close)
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
