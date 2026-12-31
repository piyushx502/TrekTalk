package com.trektalk.design.components

import android.graphics.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import com.trektalk.design.theme.MapColors

/** The picture and its frame, from edge to edge. */
private const val FACE = 44
private const val EDGE_WIDTH = 2
private const val FRAME_WIDTH = 3
private const val LETTER = 21

/** Room for the point that shows the direction, around the picture. */
private const val AROUND = 70

/** Older positions are paler, so the age shows without the words. */
private const val PALE = 150

/**
 * A picture in a circle with a frame of [frame]. With [isPale] the picture is faint,
 * and with [isGrey] it has no colours.
 */
internal fun faceImage(picture: Bitmap, density: Float, frame: Int, isPale: Boolean, isGrey: Boolean): Bitmap {
    val side = (FACE * density).toInt().coerceAtLeast(1)
    val edge = EDGE_WIDTH * density
    val inside = edge + FRAME_WIDTH * density
    val face = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    face.shader = picture.filling(side, side - 2 * inside)
    if (isPale) face.alpha = PALE
    if (isGrey) face.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    val white = smoothPaint(MapColors.Edge.toArgb())
    return createBitmap(side, side).applyCanvas {
        drawDisc(0f, white)
        drawDisc(edge, smoothPaint(frame))
        drawDisc(inside, white)
        drawDisc(inside, face)
    }
}

/**
 * The first letter of [name] in a circle, as large as a picture. With [isFull] it is white on [color], otherwise it is
 * written in [color] on white, so that the colour is not the only sign.
 */
internal fun letterImage(name: String, density: Float, color: Int, isFull: Boolean): Bitmap {
    val side = (FACE * density).toInt().coerceAtLeast(1)
    val edge = EDGE_WIDTH * density
    val white = smoothPaint(MapColors.Edge.toArgb())
    val letter = smoothPaint(if (isFull) MapColors.Edge.toArgb() else color)
    letter.textSize = LETTER * density
    letter.textAlign = Paint.Align.CENTER
    letter.isFakeBoldText = true
    val base = (side - letter.fontMetrics.run { ascent + descent }) / 2
    return createBitmap(side, side).applyCanvas {
        drawDisc(0f, white)
        drawDisc(edge, smoothPaint(color))
        if (!isFull) drawDisc(edge + FRAME_WIDTH * density, white)
        firstLetter(name)?.let { drawText(it, side / 2f, base, letter) }
    }
}

/** A disc that stays [inset] pixels away from the edge of the drawing. */
private fun Canvas.drawDisc(inset: Float, paint: Paint) =
    drawCircle(width / 2f, width / 2f, width / 2f - inset, paint)

private fun smoothPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color }

/** The middle of this picture, so large that it fills [room] pixels in the middle of a drawing of [side] pixels. */
private fun Bitmap.filling(side: Int, room: Float): Shader {
    val scale = room / minOf(width, height)
    val place = Matrix()
    place.setScale(scale, scale)
    place.postTranslate((side - width * scale) / 2, (side - height * scale) / 2)
    return BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(place) }
}

/** How far the point stands out of the circle, how far it reaches below its edge, and half of its width. */
private const val POINT_OUT = 10
private const val POINT_IN = 3
private const val POINT_HALF = 10

/** Only the point that shows the direction. It turns, and the picture above it does not. */
internal fun pointerImage(density: Float, color: Int): Bitmap {
    val side = (AROUND * density).toInt().coerceAtLeast(1)
    val middle = side / 2f
    val top = middle - FACE / 2 * density
    val base = top + POINT_IN * density
    val point = Path().apply {
        moveTo(middle, top - POINT_OUT * density)
        lineTo(middle + POINT_HALF * density, base)
        lineTo(middle - POINT_HALF * density, base)
        close()
    }
    val edge = smoothPaint(MapColors.Edge.toArgb())
    edge.style = Paint.Style.STROKE
    edge.strokeWidth = 3 * density
    edge.strokeJoin = Paint.Join.ROUND
    return createBitmap(side, side).applyCanvas {
        drawPath(point, edge)
        drawPath(point, smoothPaint(color))
    }
}

/** How far a name stands above the middle of a picture. */
internal const val FACE_GAP = 36
