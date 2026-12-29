package com.trektalk.design.components

import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Pixels of the square, and what is tried if the file is still too large. */
private val Sides = listOf(256, 192, 128, 96)
private val Qualities = listOf(82, 70, 58, 45, 30)

/** Below the limit of the server, so that a picture costs nobody much data. */
const val SMALL_PICTURE_BYTES = 12_000

/** The longest side of a small picture, in pixels. */
const val SMALL_PICTURE_SIDE = 256

/**
 * A square as a small image file. It has none of the hidden details of the photo it came from, because only the colours
 * are written. Null if it cannot be made small enough.
 */
@Throws(IOException::class)
fun smallSquare(square: Bitmap): ByteArray? {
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
