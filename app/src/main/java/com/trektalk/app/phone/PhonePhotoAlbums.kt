package com.trektalk.app.phone

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.net.toUri
import com.trektalk.shared.data.chat.PhotoAlbums
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Android has names for these two only since version 11. Version 10 ignores what it does not know.
private const val ZONE_OF_ORIGINAL = "OffsetTimeOriginal"
private const val ZONE = "OffsetTime"

/** Android's own list of photos. An app needs no permission to add photos and to look after its own. */
class PhonePhotoAlbums(private val context: Context, private val io: CoroutineContext) : PhotoAlbums {
    private val resolver: ContentResolver = context.contentResolver

    override suspend fun save(album: String, jpeg: ByteArray, time: Long): String? = withContext(io) {
        val dated = withDate(jpeg, time)
        ensureActive()
        // From here on nothing waits, so the entry is either finished or taken back.
        attempt { insert(album, time) }?.let { uri ->
            val isSaved = attempt { write(uri, dated) } == true
            if (!isSaved) attempt { resolver.delete(uri, null, null) }
            uri.toString().takeIf { isSaved }
        }
    }

    private fun insert(album: String, time: Long): Uri? {
        val name = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT).format(local(time))
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "TrekTalk_$name.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$album")
            put(MediaStore.MediaColumns.DATE_TAKEN, time * 1000)
            // Nobody else sees it before it is complete. Android deletes it by itself if the app is stopped now.
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return resolver.insert(images, values)
    }

    private fun write(uri: Uri, jpeg: ByteArray): Boolean {
        val stream = resolver.openOutputStream(uri) ?: return false
        stream.use { it.write(jpeg) }
        val finished = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        return resolver.update(uri, finished, null, null) == 1
    }

    /**
     * Android reads the date from the photo itself and forgets the other one. All hidden facts were removed before the
     * photo was sent, so without this a gallery would show the day of saving. Without the time zone, Android believes
     * the date only for about a day, and photos are often saved after 14 days.
     */
    @SuppressLint("ExifInterface") // Its security bugs are in versions of Android older than ours.
    private fun withDate(jpeg: ByteArray, time: Long): ByteArray {
        var file: File? = null
        return attempt {
            val copy = File.createTempFile("photo", ".jpg", context.cacheDir).also { file = it }
            copy.writeBytes(jpeg)
            val date = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT).format(local(time))
            ExifInterface(copy.path).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, date)
                setAttribute(ExifInterface.TAG_DATETIME, date)
                val zone = DateTimeFormatter.ofPattern("xxx", Locale.ROOT).format(local(time))
                setAttribute(ZONE_OF_ORIGINAL, zone)
                setAttribute(ZONE, zone)
                saveAttributes()
            }
            copy.readBytes()
        }.also { file?.delete() } ?: jpeg
    }

    private fun local(time: Long) = Instant.ofEpochSecond(time).atZone(ZoneId.systemDefault())

    override suspend fun has(saved: String): Boolean = withContext(io) {
        attempt {
            val hasBin = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            val columns = listOfNotNull(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.IS_TRASHED.takeIf { hasBin },
            )
            resolver.query(saved.toUri(), columns.toTypedArray(), null, null, null)?.use {
                it.moveToFirst() && (!hasBin || it.getInt(1) == 0)
            }
        } == true
    }

    /** Without room, or without the gallery, Android throws many different things. */
    private fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: IOException) {
        failed(e)
    } catch (e: RuntimeException) {
        failed(e)
    }

    private fun failed(e: Exception): Nothing? {
        Log.w("PhotoAlbums", "The gallery failed: ${e::class.simpleName}")
        return null
    }
}
