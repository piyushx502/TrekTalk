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
private const val CORNER = 0.32f

/** Room for the point that shows the direction, around the picture. */
private const val AROUND = 66

/** Older positions are paler, so the age shows without the words. */
private const val PALE = 150

/**
 * A square picture with round corners in a frame of [frame]. Only an SOS is round. With [isPale] the picture is faint,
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
        drawSquare(0f, white)
        drawSquare(edge, smoothPaint(frame))
        drawSquare(inside, white)
        drawSquare(inside, face)
    }
}

/** A square with round corners. It stays [inset] pixels away from the edge of the drawing. */
private fun Canvas.drawSquare(inset: Float, paint: Paint) {
    val round = (width - 2 * inset) * CORNER
    drawRoundRect(RectF(inset, inset, width - inset, width - inset), round, round, paint)
}

private fun smoothPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color }

/** The middle of this picture, so large that it fills [room] pixels in the middle of a drawing of [side] pixels. */
private fun Bitmap.filling(side: Int, room: Float): Shader {
    val scale = room / minOf(width, height)
    val place = Matrix()
    place.setScale(scale, scale)
    place.postTranslate((side - width * scale) / 2, (side - height * scale) / 2)
    return BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(place) }
}

/** Only the point that shows the direction. It turns, and the picture above it does not. */
internal fun pointerImage(density: Float, color: Int): Bitmap {
    val side = (AROUND * density).toInt().coerceAtLeast(1)
    val middle = side / 2f
    val base = middle - (FACE / 2 - 1) * density
    val point = Path().apply {
        moveTo(middle, base - 9 * density)
        lineTo(middle + 8 * density, base)
        lineTo(middle - 8 * density, base)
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
internal const val FACE_GAP = 33
