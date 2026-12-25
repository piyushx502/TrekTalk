package com.trektalk.shared.data.chat

import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.Urgency
import com.trektalk.shared.domain.chat.jpegSize
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.storage.PhotoOnServer
import com.trektalk.shared.storage.TrekDatabase
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LONGEST_PAUSE_SECONDS = 60L

/** Whether photos load by themselves at the moment. */
fun loadsPhotos(setting: Flow<PhotoLoading>, isFree: Flow<Boolean>): Flow<Boolean> =
    combine(setting, isFree) { loading, free ->
        when (loading) {
            PhotoLoading.Always -> true
            PhotoLoading.OnlyWifi -> free
            PhotoLoading.AfterTap -> false
        }
    }.distinctUntilChanged()

/** Gets the photos of others from the server, one after the other. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PhotoLoader(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    /** See [loadsPhotos]. */
    loadsByItself: Flow<Boolean>,
    scope: CoroutineScope,
    private val io: CoroutineContext,
    private val now: () -> Long,
) {
    private val dao = database.chatDao()
    private val mutableLoading = MutableStateFlow(emptySet<Pair<String, MessageId>>())

    /** By roomId. */
    val loading: StateFlow<Set<Pair<String, MessageId>>> = mutableLoading.asStateFlow()

    /** What the user has tapped goes before everything that loads by itself. */
    private val taps = Urgency(now)
    private val turn = Mutex()

    /** There may be something new to load. */
    private val changed = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            database.invalidationTracker.createFlow("chat_photos").collect { changed.trySend(Unit) }
        }
        scope.launch { loadsByItself.distinctUntilChanged().collectLatest { if (it) loadAll() } }
    }

    private suspend fun loadAll(): Unit = coroutineScope {
        val squads = squads() ?: return@coroutineScope
        val ready = MutableStateFlow(emptySet<String>())
        launch {
            squads.roomsReadyForPhotos.collect {
                ready.value = it
                changed.trySend(Unit)
            }
        }
        val failed = mutableMapOf<Pair<String, MessageId>, Int>()
        var pause = 2L
        while (true) {
            // The newest, but one that does not work must not hold up the others.
            val next = withContext(io) { dao.photosToLoad(now()) }.filter { it.roomId in ready.value }
                .minByOrNull { failed[it.key] ?: 0 }
            if (next == null) {
                changed.receive()
                continue
            }
            // Null if it has stopped, because something more urgent must be read first or the connection is gone.
            val isDone = ready.map { next.roomId in it }.distinctUntilChanged()
                .mapLatest { isReady -> if (isReady) taps.afterwards { get(next.roomId, next.id) } else null }.first()
            if (isDone == true) {
                failed -= next.key
                pause = 2
            } else if (isDone == false) {
                failed[next.key] = (failed[next.key] ?: 0) + 1
                withTimeoutOrNull(pause * 1000) { changed.receive() }
                pause = (pause * 2).coerceAtMost(LONGEST_PAUSE_SECONDS)
            }
        }
    }

    /** Because of a tap. Tries it once, and returns when it is here or has failed. */
    suspend fun load(roomId: String, id: MessageId) {
        val key = roomId to id
        // It is on its way already. Starting again would only take longer.
        loading.first { key !in it }
        taps.now {
            turn.withLock {
                get(roomId, id)
            }
        }
    }

    /** It may have come or have been deleted while this waited for its turn. */
    private suspend fun get(roomId: String, id: MessageId): Boolean =
        withContext(io) { dao.photoToLoad(roomId, id, now()) }?.let { fetch(it) } ?: true

    /** False if the server could not be asked. Only the server's own answer means that a photo is gone. */
    private suspend fun fetch(photo: PhotoOnServer): Boolean {
        val squads = squads() ?: return false
        mutableLoading.update { it + photo.key }
        try {
            val jpeg = squads.fetchPhoto(photo.roomId, photo.storedId, photo.id.senderId)
            withContext(io) {
                // A phone with a changed app could send anything.
                if (jpeg?.size == photo.bytes && jpegSize(jpeg) == photo.width to photo.height) {
                    dao.setJpeg(photo.roomId, photo.id, jpeg)
                } else {
                    dao.setGone(photo.roomId, photo.id)
                }
            }
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        } finally {
            mutableLoading.update { it - photo.key }
        }
    }

    private val PhotoOnServer.key get() = roomId to id
}
