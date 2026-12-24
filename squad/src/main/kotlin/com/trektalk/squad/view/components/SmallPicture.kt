package com.trektalk.squad.view.components

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.os.Build
import android.util.Size
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Pixels of the square, and what is tried if the file is still too large. */
private val Sides = listOf(256, 192, 128, 96)
private val Qualities = listOf(82, 70, 58, 45, 30)

/** Below the limit of the server, so that a squad costs nobody much data. */
internal const val SMALL_PICTURE_BYTES = 12_000

/** No phone takes larger photos. A file that says so is damaged, or made to fill the memory. */
private const val MOST_PIXELS = 300_000_000L

/**
 * The middle of a photo as a small square image file. It is upright and has none of the photo's hidden details, because
 * only the colours are written again. Null if it cannot be read.
 */
internal suspend fun smallPicture(
    photo: ImageDecoder.Source, work: CoroutineDispatcher = Dispatchers.IO,
): ByteArray? = withContext(work) {
    try {
        shrink(ImageDecoder.decodeBitmap(photo) { decoder, info, _ -> decoder.takeSquare(info.size) })
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}

/** The decoder has already turned the photo as it was held. It keeps only as much as the small square needs. */
private fun ImageDecoder.takeSquare(size: Size) {
    if (size.width.toLong() * size.height > MOST_PIXELS) throw IOException("too large")
    val shorter = minOf(size.width, size.height)
    val side = minOf(shorter, Sides.first())
    val scale = side.toFloat() / shorter
    val width = (size.width * scale).roundToInt().coerceAtLeast(side)
    val height = (size.height * scale).roundToInt().coerceAtLeast(side)
    val left = (width - side) / 2
    val top = (height - side) / 2
    setTargetSize(width, height)
    crop = Rect(left, top, left + side, top + side)
    allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
}

private fun shrink(square: Bitmap): ByteArray? {
    for (side in Sides) {
        val image = if (side < square.width) square.scale(side, side) else square
        for (quality in Qualities) {
            val bytes = image.toWebP(quality)
            if (bytes.size <= SMALL_PICTURE_BYTES) return bytes
        }
    }
    return null
}

private fun Bitmap.toWebP(quality: Int): ByteArray {
    @Suppress("DEPRECATION") // The new name of the same format needs Android 11.
    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
    val out = ByteArrayOutputStream()
    if (!compress(format, quality, out)) throw IOException("not written")
    return out.toByteArray()
}
