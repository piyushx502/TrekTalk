package com.trektalk.design.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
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
    val bitmap = createBitmap(side, side)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun square(inset: Float, color: Int) {
        val round = (side - 2 * inset) * CORNER
        paint.color = color
        canvas.drawRoundRect(RectF(inset, inset, side - inset, side - inset), round, round, paint)
    }
    val edge = EDGE_WIDTH * density
    val inside = edge + FRAME_WIDTH * density
    square(0f, MapColors.Edge.toArgb())
    square(edge, frame)
    square(inside, MapColors.Edge.toArgb())

    val shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val scale = (side - 2 * inside) / minOf(picture.width, picture.height)
    shader.setLocalMatrix(
        Matrix().apply {
            setScale(scale, scale)
            postTranslate((side - picture.width * scale) / 2, (side - picture.height * scale) / 2)
        },
    )
    val face = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    face.shader = shader
    if (isPale) face.alpha = PALE
    if (isGrey) face.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    val round = (side - 2 * inside) * CORNER
    canvas.drawRoundRect(RectF(inside, inside, side - inside, side - inside), round, round, face)
    return bitmap
}

/** Only the point that shows the direction. It turns, and the picture above it does not. */
internal fun pointerImage(density: Float, color: Int): Bitmap {
    val side = (AROUND * density).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(side, side)
    val canvas = Canvas(bitmap)
    val middle = side / 2f
    val base = middle - (FACE / 2 - 1) * density
    val point = Path().apply {
        moveTo(middle, base - 9 * density)
        lineTo(middle + 8 * density, base)
        lineTo(middle - 8 * density, base)
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.strokeJoin = Paint.Join.ROUND
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3 * density
    paint.color = MapColors.Edge.toArgb()
    canvas.drawPath(point, paint)
    paint.style = Paint.Style.FILL
    paint.color = color
    canvas.drawPath(point, paint)
    return bitmap
}

/** How far a name stands above the middle of a picture. */
internal const val FACE_GAP = 33
