package com.trektalk.squad.view.components

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.os.BundleCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the user has to be told about photos that were chosen. */
internal sealed interface DraftNews {
    data class NoneReadable(val count: Int) : DraftNews

    /** By their numbers. The others were sent. */
    data class NotSent(val numbers: List<Int>) : DraftNews
    data object NotInSquad : DraftNews
}

/** What became of the place with this draft [id]. */
internal data class PlaceResult(val id: String, val what: PlaceSent)

/** The words that go with the own place. */
@Stable
internal class PlaceDraft(words: TextFieldValue = TextFieldValue(), id: String = newDraft()) {
    /** One of these sends one place. */
    var id: String = id
        private set
    var words by mutableStateOf(words)
    var isSending by mutableStateOf(false)

    /** The sheet that shows it takes it away. */
    var result by mutableStateOf<PlaceResult?>(null)

    fun clear() {
        words = TextFieldValue()
        id = newDraft()
    }
}

/**
 * What is put together for one chat apart from its message field. It outlives the page, so that turning the phone or
 * opening another chat neither loses it nor sends it twice.
 */
@Stable
internal class ChatDrafts(
    private val scope: CoroutineScope, private val context: Context, val photos: PhotoDraft = PhotoDraft(),
    val place: PlaceDraft = PlaceDraft(), wordsLeft: String = "",
) {
    private val files = PhotoFiles(context)
    private var preparing: Job? = null

    /** Null once it was told. */
    var news by mutableStateOf<DraftNews?>(null)

    /** Written for photos that are not there any more. They belong into the message field. */
    var wordsLeft by mutableStateOf(wordsLeft)

    init {
        prepare()
    }

    /** False if not all of them had room. */
    fun add(uris: List<Uri>, isFromGallery: Boolean): Boolean {
        val hadRoom = photos.add(uris, isFromGallery)
        prepare()
        return hadRoom
    }

    private fun prepare() {
        if (preparing?.isActive == true || photos.chosen.isEmpty()) return
        preparing = scope.launch {
            while (true) photos.prepare(photos.chosen.firstOrNull() ?: break, context, files)
            if (!photos.isOpen && photos.unreadable.isNotEmpty()) {
                news = DraftNews.NoneReadable(photos.unreadable.size)
                leaveWords()
            }
        }
    }

    fun takeOut(photo: ReadyPhoto) {
        if (photos.isSending) return
        val words = photos.words
        photos.takeOut(photo)
        if (!photos.isOpen) {
            photos.words = words
            leaveWords()
        }
    }

    private fun leaveWords() {
        wordsLeft = listOf(wordsLeft, photos.words.text.trim()).filter { it.isNotEmpty() }.joinToString("\n")
        photos.clear()
    }

    /** The user closes the page and wants none of it. What is on its way already cannot be stopped. */
    fun dropPhotos() {
        if (!photos.isSending) photos.clear()
    }

    /** A second call does nothing until the first is done. If no photo was sent, the page stays. */
    fun sendPhotos(send: suspend (List<OutgoingPhoto>, String, String) -> PhotosSent) {
        if (photos.isSending || photos.ready.isEmpty()) return
        photos.isSending = true
        scope.launch {
            try {
                val all = photos.ready.toList()
                val read = photos.read()
                val result = if (read.isEmpty()) {
                    PhotosSent(emptyList())
                } else {
                    send(read.map { it.second }, photos.words.text, photos.id)
                }
                val sent = read.map { it.first } - result.refused.mapNotNull { read.getOrNull(it)?.first }.toSet()
                val left = all - sent.toSet()
                if (sent.isNotEmpty() || !result.isInSquad) photos.clear()
                if (!result.isInSquad) {
                    news = DraftNews.NotInSquad
                } else if (left.isNotEmpty()) {
                    news = DraftNews.NotSent(left.map { it.number }.sorted())
                }
            } finally {
                photos.isSending = false
            }
        }
    }

    fun sendPlace(found: FoundPlace, send: suspend (FoundPlace, String, String) -> PlaceSent) {
        if (place.isSending) return
        place.isSending = true
        place.result = null
        scope.launch {
            try {
                val id = place.id
                val what = send(found, place.words.text, id)
                // The words stay for a new place.
                if (what != PlaceSent.TooOld) place.clear()
                place.result = PlaceResult(id, what)
            } finally {
                place.isSending = false
            }
        }
    }

    fun dropPlace() {
        if (!place.isSending) place.clear()
    }

    val isEmpty: Boolean get() = !photos.isOpen && place.words.text.isEmpty() && wordsLeft.isEmpty()

    fun saved(): ArrayList<Any> = arrayListOf(photos.saved(), place.words.text, place.id, wordsLeft)

    companion object {
        fun of(saved: List<*>, scope: CoroutineScope, context: Context) = ChatDrafts(
            scope, context, PhotoDraft.of(saved[0] as List<*>),
            PlaceDraft(textOf(saved[1] as String), saved[2] as String), saved[3] as String,
        )
    }
}

/** The drafts of all chats. It belongs to the window, because a tapped notification opens a new page. */
internal class DraftsViewModel(state: SavedStateHandle, private val context: Application) : ViewModel() {
    private val chats = mutableMapOf<String, ChatDrafts>()

    init {
        val saved = state.get<Bundle>(KEY) ?: Bundle()
        for (roomId in saved.keySet()) {
            val chat = BundleCompat.getSerializable(saved, roomId, ArrayList::class.java) ?: continue
            chats[roomId] = ChatDrafts.of(chat, viewModelScope, context)
        }
        state.setSavedStateProvider(KEY) {
            Bundle().apply {
                // A place without words is worth keeping while it is sent: its ID stops a second one.
                for ((roomId, chat) in chats) {
                    if (!chat.isEmpty || chat.place.isSending) putSerializable(roomId, chat.saved())
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) { PhotoFiles(context).deleteOld() }
    }

    fun of(roomId: String): ChatDrafts = chats.getOrPut(roomId) { ChatDrafts(viewModelScope, context) }

    private companion object {
        const val KEY = "drafts"
    }
}

@Composable
internal fun chatDrafts(roomId: String): ChatDrafts {
    val app = LocalContext.current.applicationContext as Application
    val window = LocalActivity.current as? ViewModelStoreOwner ?: checkNotNull(LocalViewModelStoreOwner.current)
    return viewModel(window) { DraftsViewModel(createSavedStateHandle(), app) }.of(roomId)
}
