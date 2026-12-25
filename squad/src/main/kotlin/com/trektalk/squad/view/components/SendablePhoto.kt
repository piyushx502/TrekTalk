package com.trektalk.squad.view.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.util.Size
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.trektalk.shared.domain.chat.MAX_PHOTO_BYTES
import com.trektalk.shared.domain.chat.MAX_PHOTO_SIDE
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The longer side, and what is tried if the file is still too large. */
private val LongerSides = listOf(MAX_PHOTO_SIDE, 1_024, 800, 640, 480, 320)
private val Qualities = listOf(82, 74, 66, 58, 50)

/** So that a photo also gets through where the signal is weak. */
internal const val AIMED_PHOTO_BYTES = 70_000

/** No phone takes larger photos. A file that says so is damaged, or made to fill the memory. */
private const val MOST_PIXELS = 300_000_000L

internal class SmallPhoto(val jpeg: ByteArray, val width: Int, val height: Int)

/**
 * A photo as it is sent. It is upright and has none of the hidden facts, such as the place and the time, because only
 * the colours are written again. Null if it cannot be read.
 */
internal suspend fun sendablePhoto(
    photo: ImageDecoder.Source, work: CoroutineDispatcher = Dispatchers.IO,
): SmallPhoto? = withContext(work) {
    try {
        val read = ImageDecoder.decodeBitmap(photo) { decoder, info, _ -> decoder.takeSmall(info.size) }
        val whole = read.onWhite()
        read.recycle()
        shrink(whole) { ensureActive() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}

/** The decoder has already turned the photo as it was held. It never holds more of it than what is sent. */
private fun ImageDecoder.takeSmall(size: Size) {
    if (size.width.toLong() * size.height > MOST_PIXELS) throw IOException("too large")
    val (width, height) = fitting(size.width, size.height, MAX_PHOTO_SIDE)
    setTargetSize(width, height)
    allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
}

/** A small photo is not blown up, and a very long one keeps at least one dot across. */
private fun fitting(width: Int, height: Int, side: Int): Pair<Int, Int> {
    val scale = minOf(1f, side.toFloat() / maxOf(width, height))
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

/** The file that is sent has nothing see-through. Without this it would be black. */
private fun Bitmap.onWhite(): Bitmap {
    val white = createBitmap(width, height)
    white.eraseColor(Color.WHITE)
    Canvas(white).drawBitmap(this, 0f, 0f, null)
    return white
}

private fun shrink(photo: Bitmap, onStep: () -> Unit): SmallPhoto? {
    var last: SmallPhoto? = null
    val longer = maxOf(photo.width, photo.height)
    for (side in LongerSides) {
        // It is as small as this already.
        if (last != null && side >= longer) continue
        val (width, height) = fitting(photo.width, photo.height, side)
        val image = if (width == photo.width && height == photo.height) photo else photo.scale(width, height)
        for (quality in Qualities) {
            onStep()
            last = SmallPhoto(image.toJpeg(quality), width, height)
            if (last.jpeg.size <= AIMED_PHOTO_BYTES) return last
        }
        if (image !== photo) image.recycle()
    }
    return last?.takeIf { it.jpeg.size <= MAX_PHOTO_BYTES }
}

private fun Bitmap.toJpeg(quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    if (!compress(Bitmap.CompressFormat.JPEG, quality, out)) throw IOException("not written")
    return out.toByteArray()
}
