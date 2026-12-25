package com.trektalk.shared.presentation.chat

import androidx.lifecycle.ViewModel
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.data.chat.PhotoAlbums
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.PhotoToSave
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.presentation.asState
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** Everything sent before this is deleted today or tomorrow, as in Chats.expiringPhotos. */
fun deletedSoon(now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): Long {
    val today = Instant.fromEpochSeconds(now).toLocalDateTime(zone).date
    return today.plus(2, DateTimeUnit.DAY).atStartOfDayIn(zone).epochSeconds - KEEP_CHAT_SECONDS
}

/** What a sheet about the photos of one chat shows. */
data class SavingState(
    /** Null until they are read. After saving, only those that could not be saved are left. */
    val photos: List<PhotoToSave>? = null,
    val isSaving: Boolean = false,
    /** Null before the first try. */
    val result: PhotoSaver.Result? = null,
)

/**
 * Puts photos into the gallery, and knows which of them would be lost. [work] outlives the page, so that what was begun
 * is finished. [chats] is null in a build without a server, and [albums] where there is no gallery.
 */
class SavePhotosViewModel(
    private val chats: Chats?,
    albums: PhotoAlbums?,
    private val work: CoroutineScope,
    private val now: () -> Long = ::secondsNow,
) : ViewModel() {
    private val saver = if (chats != null && albums != null) PhotoSaver(chats, albums) else null
    val canSave: Boolean = saver != null

    private val mutableState = MutableStateFlow(SavingState())
    val state: StateFlow<SavingState> = mutableState.asStateFlow()

    val expiring: StateFlow<List<ExpiringPhotos>> =
        (chats?.expiringPhotos ?: flowOf(emptyList())).asState(this, emptyList())

    /** Null until they are read. */
    val leftChats: StateFlow<List<LeftChat>?> =
        (chats?.leftChats ?: flowOf(emptyList())).map<List<LeftChat>, List<LeftChat>?> { it }.asState(this, null)

    private var looksAt: Pair<String, Boolean>? = null
    private var looking: Job? = null

    /** A sheet about this chat is open. With [onlySoon] it is only about what is deleted within a day. */
    fun look(roomId: String, onlySoon: Boolean) {
        // The phone was turned, and the sheet is still the same.
        if (looksAt == roomId to onlySoon) return
        close()
        looksAt = roomId to onlySoon
        looking = work.launch { mutableState.value = SavingState(read(roomId, onlySoon)) }
    }

    /** What is being saved goes on. */
    fun close() {
        looking?.cancel()
        looksAt = null
        mutableState.value = SavingState()
    }

    private fun until(onlySoon: Boolean) = if (onlySoon) deletedSoon(now()) else Long.MAX_VALUE

    private suspend fun read(roomId: String, onlySoon: Boolean): List<PhotoToSave> {
        val until = until(onlySoon)
        if (saver == null) return emptyList()
        return chats?.photosToSave(roomId).orEmpty().filter { it.time < until }
    }

    /** The JPEG, for a small picture. Null if it is not on this phone. */
    suspend fun photo(roomId: String, id: MessageId): ByteArray? = chats?.photo(roomId, id)

    private val inHand = mutableSetOf<MessageId>()

    /** One photo that the user looks at. It is finished even if the page is closed. Null if that has begun already. */
    suspend fun save(roomId: String, squad: String, id: MessageId, time: Long): Boolean? {
        val saver = saver ?: return false
        if (!inHand.add(id)) return null
        return work.async {
            try {
                saver.save(roomId, squad, id, time)
            } finally {
                inHand -= id
            }
        }.await()
    }

    /** All that the sheet is about. */
    fun saveAll(squad: String) {
        val saver = saver ?: return
        val about = looksAt ?: return
        if (mutableState.value.isSaving) return
        val (roomId, onlySoon) = about
        mutableState.value = mutableState.value.copy(isSaving = true, result = null)
        work.launch {
            val result = saver.saveAll(roomId, squad, until(onlySoon))
            val left = read(roomId, onlySoon)
            if (looksAt == about) mutableState.value = SavingState(left, result = result)
        }
    }

    /** The chat of a squad that this phone is no longer in is deleted now. */
    fun forget(roomId: String) {
        val chats = chats ?: return
        work.launch { chats.forgetLeftChat(roomId) }
    }
}
