package com.trektalk.squad.view.components

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.trektalk.shared.domain.chat.MAX_PHOTOS_AT_ONCE
import com.trektalk.shared.domain.chat.OutgoingPhoto
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** After this long, nobody comes back to a photo that was not sent. */
private const val OLD_MILLIS = 24 * 60 * 60 * 1000L

/**
 * Photos on their way into a message. They wait in a folder that only this app can read, already small and without
 * hidden facts, so that the page comes back as it was after Android has closed the app.
 */
internal class PhotoFiles(context: Context) {
    private val folder = File(context.cacheDir, "photos")

    /** The only folder of photos from which the app can give a file to another app. */
    private val camera = File(context.cacheDir, "camera")

    /** For the camera, which writes the photo in full into it. */
    fun empty(): File = newIn(camera)

    fun keep(jpeg: ByteArray): File = newIn(folder).apply { writeBytes(jpeg) }

    private fun newIn(folder: File): File {
        folder.mkdirs()
        return File.createTempFile("photo", ".jpg", folder)
    }

    fun deleteOld(now: Long = System.currentTimeMillis()) {
        for (place in listOf(folder, camera)) {
            place.listFiles()?.filter { now - it.lastModified() > OLD_MILLIS }?.forEach { it.delete() }
        }
    }
}

/** [number] is its place in the order in which the photos were chosen. */
internal data class ChosenPhoto(val uri: String, val isFromGallery: Boolean, val number: Int)

/** One that can be sent as it is. */
internal data class ReadyPhoto(
    val file: String, val width: Int, val height: Int, val isFromGallery: Boolean, val number: Int,
)

/** The page on which photos are looked at before they are sent. It is there while it has a photo. */
@Stable
internal class PhotoDraft(
    ready: List<ReadyPhoto> = emptyList(), chosen: List<ChosenPhoto> = emptyList(), unreadable: List<Int> = emptyList(),
    words: TextFieldValue = TextFieldValue(), shown: Int = 0, private var numbers: Int = 0, id: String = newDraft(),
) {
    /** The chat sends nothing twice under the same one, also if Android closes the app meanwhile. */
    var id: String = id
        private set

    /** Then nothing can be changed any more. */
    var isSending by mutableStateOf(false)

    val ready: SnapshotStateList<ReadyPhoto> = mutableStateListOf<ReadyPhoto>().apply { addAll(ready) }

    /** They are still being made small. */
    val chosen: SnapshotStateList<ChosenPhoto> = mutableStateListOf<ChosenPhoto>().apply { addAll(chosen) }

    /** The numbers of those that are left out. */
    val unreadable: SnapshotStateList<Int> = mutableStateListOf<Int>().apply { addAll(unreadable) }
    var words by mutableStateOf(words)

    /** The one that stands large, as a place in [ready]. */
    var shown by mutableIntStateOf(shown)

    val isOpen: Boolean get() = ready.isNotEmpty() || chosen.isNotEmpty()

    /** So many more can be added. */
    val room: Int get() = (MAX_PHOTOS_AT_ONCE - ready.size - chosen.size).coerceAtLeast(0)

    /** False if not all of them had room. */
    fun add(uris: List<Uri>, isFromGallery: Boolean): Boolean {
        if (!isOpen) {
            numbers = 0
            unreadable.clear()
        }
        val fitting = uris.take(room)
        for (uri in fitting) chosen += ChosenPhoto(uri.toString(), isFromGallery, ++numbers)
        return fitting.size == uris.size
    }

    fun takeOut(photo: ReadyPhoto) {
        ready -= photo
        File(photo.file).delete()
        shown = shown.coerceIn(0, (ready.size - 1).coerceAtLeast(0))
        if (!isOpen) clear()
    }

    /** Nothing of it is kept. */
    fun clear() {
        for (photo in ready) File(photo.file).delete()
        for (photo in chosen) photo.deleteOwn()
        ready.clear()
        chosen.clear()
        unreadable.clear()
        words = TextFieldValue()
        shown = 0
        id = newDraft()
    }

    /** What the camera wrote belongs to this app. A photo in the gallery is never touched. */
    private fun ChosenPhoto.deleteOwn() {
        if (!isFromGallery) Uri.parse(uri).path?.let { File(it).delete() }
    }

    suspend fun prepare(photo: ChosenPhoto, context: Context, files: PhotoFiles) {
        val small = sendablePhoto(ImageDecoder.createSource(context.contentResolver, Uri.parse(photo.uri)))
        val file = withContext(Dispatchers.IO) {
            try {
                small?.let { files.keep(it.jpeg) }
            } catch (_: IOException) {
                null
            }
        }
        photo.deleteOwn()
        // The page may have been closed meanwhile.
        if (!chosen.remove(photo)) {
            file?.delete()
        } else if (small == null || file == null) {
            unreadable += photo.number
        } else {
            ready += ReadyPhoto(file.path, small.width, small.height, photo.isFromGallery, photo.number)
        }
    }

    /** Those that can still be read. */
    suspend fun read(): List<Pair<ReadyPhoto, OutgoingPhoto>> {
        val all = ready.toList()
        return withContext(Dispatchers.IO) { all.mapNotNull { photo -> photo.read()?.let { photo to it } } }
    }

    /** Null if Android has made room meanwhile. */
    private fun ReadyPhoto.read(): OutgoingPhoto? = try {
        OutgoingPhoto(File(file).readBytes(), width, height, isFromGallery)
    } catch (_: IOException) {
        null
    }

    /** Only names of files and numbers. A picture would be too large. */
    fun saved(): ArrayList<Any> = arrayListOf(
        ArrayList(ready.flatMap { listOf(it.file, it.width, it.height, it.isFromGallery, it.number) }),
        ArrayList(chosen.flatMap { listOf(it.uri, it.isFromGallery, it.number) }),
        ArrayList(unreadable), words.text, shown, numbers, id,
    )

    companion object {
        fun of(saved: List<*>): PhotoDraft {
            val ready = (saved[0] as List<*>).chunked(5) {
                ReadyPhoto(it[0] as String, it[1] as Int, it[2] as Int, it[3] as Boolean, it[4] as Int)
            }
            val chosen = (saved[1] as List<*>).chunked(3) {
                ChosenPhoto(it[0] as String, it[1] as Boolean, it[2] as Int)
            }
            return PhotoDraft(
                // Android may have made room meanwhile.
                ready.filter { File(it.file).exists() }, chosen, (saved[2] as List<*>).filterIsInstance<Int>(),
                textOf(saved[3] as String), saved[4] as Int, saved[5] as Int, saved[6] as String,
            )
        }
    }
}

internal fun newDraft(): String = UUID.randomUUID().toString()

internal fun textOf(words: String) = TextFieldValue(words, TextRange(words.length))
