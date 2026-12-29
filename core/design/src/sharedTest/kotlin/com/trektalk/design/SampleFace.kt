package com.trektalk.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream

/** A drawn face, as a stand-in for a photo. */
fun sampleFace(ground: Int = 0xFF9FC4D8.toInt()): Bitmap {
    val bitmap = createBitmap(200, 200)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(ground)
    paint.color = 0xFFD9803F.toInt()
    canvas.drawOval(RectF(30f, 130f, 170f, 280f), paint)
    paint.color = 0xFFC68A5E.toInt()
    canvas.drawOval(RectF(60f, 40f, 140f, 140f), paint)
    paint.color = Color.BLACK
    canvas.drawCircle(84f, 84f, 6f, paint)
    canvas.drawCircle(116f, 84f, 6f, paint)
    return bitmap
}

fun sampleFaceFile(ground: Int = 0xFF9FC4D8.toInt()): ByteArray = ByteArrayOutputStream().also {
    sampleFace(ground).compress(Bitmap.CompressFormat.PNG, 100, it)
}.toByteArray()
