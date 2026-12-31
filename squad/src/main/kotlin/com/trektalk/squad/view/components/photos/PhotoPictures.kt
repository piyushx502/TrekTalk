package com.trektalk.squad.view.components.photos

import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.trektalk.shared.domain.chat.MAX_PHOTO_SIDE
import com.trektalk.shared.domain.message.MessageId
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.roundToInt
import kotlinx.coroutines.*

/** About ten photos as large as they stand in the chat. */
private const val KEPT_BYTES = 24 * 1024 * 1024

/**
 * The photos of one chat as pictures. They are made apart from the screen, only as large as they are shown, and the
 * last ones are kept for a while, so that nothing flickers when the page is moved back. [read] gives the file.
 */
internal class PhotoPictures(
    private val read: suspend (MessageId) -> ByteArray? = { null },
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val kept = object : LruCache<MessageId, ImageBitmap>(KEPT_BYTES) {
        override fun sizeOf(key: MessageId, value: ImageBitmap) = value.width * value.height * 4
    }

    fun kept(id: MessageId): ImageBitmap? = kept[id]

    /** Large enough to fill an area of [width] times [height]. Null if it is not here or cannot be read. */
    suspend fun small(id: MessageId, width: Int, height: Int): ImageBitmap? =
        kept(id) ?: read(id)?.let { readPicture(it, width, height, work) }?.also { kept.put(id, it) }

    suspend fun whole(id: MessageId): ImageBitmap? =
        read(id)?.let { readPicture(it, MAX_PHOTO_SIDE, MAX_PHOTO_SIDE, work) }
}

internal val LocalPhotoPictures = staticCompositionLocalOf { PhotoPictures() }

/**
 * Fills an area of [width] times [height], and is never larger than the photo itself. Null if it is no picture, or one
 * that this app would never send, because that could fill the memory.
 */
internal suspend fun readPicture(
    file: ByteArray, width: Int, height: Int, work: CoroutineDispatcher = Dispatchers.Default,
): ImageBitmap? = pictureOrNull(work) {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(file))) { decoder, info, _ ->
        val size = info.size
        if (maxOf(size.width, size.height) > MAX_PHOTO_SIDE) throw IOException("too large")
        val scale = maxOf(width.toFloat() / size.width, height.toFloat() / size.height).coerceAtMost(1f)
        decoder.scaleTo(
            (size.width * scale).roundToInt().coerceAtLeast(1), (size.height * scale).roundToInt().coerceAtLeast(1),
        )
    }.asImageBitmap()
}

/** No phone takes larger photos. A file that says so is damaged, or made to fill the memory. */
private const val MOST_PIXELS = 300_000_000L

internal fun Size.refuseHuge() {
    if (width.toLong() * height > MOST_PIXELS) throw IOException("too large")
}

/** The picture comes in this size, in the memory and the colours that every part of the phone can read. */
internal fun ImageDecoder.scaleTo(width: Int, height: Int) {
    setTargetSize(width, height)
    allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
}

/** Runs [read] in the background. Null if the picture is broken, or too large for the memory. */
internal suspend fun <T> pictureOrNull(
    work: CoroutineDispatcher, read: CoroutineScope.() -> T?,
): T? = withContext(work) {
    try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}
