package com.trektalk.squad.view.components.photos

import android.graphics.*
import android.util.Size
import com.trektalk.design.components.SMALL_PICTURE_SIDE
import com.trektalk.design.components.smallSquare
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * The middle of a photo as a small square image file. It is upright and has none of the photo's hidden details, because
 * only the colours are written again. Null if it cannot be read.
 */
internal suspend fun smallPicture(
    photo: ImageDecoder.Source, work: CoroutineDispatcher = Dispatchers.IO,
): ByteArray? = pictureOrNull(work) {
    smallSquare(ImageDecoder.decodeBitmap(photo) { decoder, info, _ -> decoder.takeSquare(info.size) })
}

/** The decoder has already turned the photo as it was held. It keeps only as much as the small square needs. */
private fun ImageDecoder.takeSquare(size: Size) {
    size.refuseHuge()
    val shorter = minOf(size.width, size.height)
    val side = minOf(shorter, SMALL_PICTURE_SIDE)
    val scale = side.toFloat() / shorter
    val width = (size.width * scale).roundToInt().coerceAtLeast(side)
    val height = (size.height * scale).roundToInt().coerceAtLeast(side)
    val left = (width - side) / 2
    val top = (height - side) / 2
    scaleTo(width, height)
    crop = Rect(left, top, left + side, top + side)
}
