package com.trektalk.shared.presentation.chat

import androidx.lifecycle.ViewModel
import com.trektalk.shared.data.chat.ChatVoice
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/** [hits] are for these [words]. Null until the first search is done. */
data class FoundMessages(val words: String, val hits: List<ChatHit>)

data class ChatListState(
    /** By roomId. */
    val previews: Map<String, ChatPreview> = emptyMap(),
    val found: FoundMessages? = null,
    /** The squad that a recorded voice message still waits for, or null. */
    val recordingIn: String? = null,
)

/** What the list of squads shows of their chats, and the search in all of them. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModel(private val chats: Chats?, voice: ChatVoice?) : ViewModel() {
    private val words = MutableStateFlow("")

    private val found = words.mapLatest { words ->
        when {
            words.isEmpty() || chats == null -> null

            else -> {
                // Most people have not finished typing.
                delay(PAUSE_MILLIS)
                FoundMessages(words, chats.search(words))
            }
        }
    }

    // Its loudness changes many times a second, which is nothing to the list.
    private val recordingIn: Flow<String?> =
        (voice?.recording ?: MutableStateFlow(null)).map { it?.roomId }.distinctUntilChanged()

    val state: StateFlow<ChatListState> =
        combine(chats?.previews ?: MutableStateFlow(emptyMap()), found, recordingIn, ::ChatListState)
            .asState(this, ChatListState(chats?.previews?.value.orEmpty()))

    fun search(text: String) {
        words.value = text.trim()
    }

    private companion object {
        const val PAUSE_MILLIS = 200L
    }
}
