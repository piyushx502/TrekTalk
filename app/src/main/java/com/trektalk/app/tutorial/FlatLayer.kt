package com.trektalk.app.tutorial

import android.graphics.*
import kotlin.math.ceil

/**
 * Paints a layer flat and then only tilts the finished picture. Phones are slow at drawing tilted shapes, and this way
 * most layers need no new painting while the camera moves.
 */
internal class FlatLayer {
    private val node = RenderNode("tutorial")
    private val window = RectF()
    private val layerPaint = Paint()
    private var paintedScale = 0f

    /** [need] is what can be seen. With [slack] around it, a picture can be used for longer, unless it [isStale]. */
    fun draw(
        canvas: Canvas,
        matrix: Matrix,
        need: RectF,
        scale: Float,
        slack: Float = 0f,
        isStale: Boolean = true,
        colors: ColorFilter? = null,
        paint: (Canvas) -> Unit,
    ) {
        layerPaint.colorFilter = colors
        if (!canvas.isHardwareAccelerated) {
            canvas.saveLayer(null, layerPaint)
            canvas.through(matrix, paint)
            canvas.restore()
            return
        }
        val fits = paintedScale == scale && window.contains(need)
        if (!fits) {
            window.set(need)
            window.inset(-slack, -slack)
            paintedScale = scale
            // In steps, so that the phone can keep using the same memory.
            val width = ceil(window.width() * scale / 64f).toInt() * 64
            val height = ceil(window.height() * scale / 64f).toInt() * 64
            node.setPosition(0, 0, width, height)
        }
        if (isStale || !fits || !node.hasDisplayList()) {
            val recording = node.beginRecording()
            recording.scale(scale, scale)
            recording.translate(-window.left, -window.top)
            paint(recording)
            node.endRecording()
        }
        node.setUseCompositingLayer(true, layerPaint)
        canvas.through(matrix) {
            it.translate(window.left, window.top)
            it.scale(1f / scale, 1f / scale)
            it.drawRenderNode(node)
        }
    }
}

internal inline fun Canvas.through(matrix: Matrix, paint: (Canvas) -> Unit) {
    save()
    concat(matrix)
    paint(this)
    restore()
}

/**
 * Lets a landscape be painted once in red, green, blue and black. The filter then turns these into the colors of the
 * moment, without painting again.
 */
internal class ColorSwap(private vararg val names: String) : SceneValues {
    private val still = Matrix()
    private var lastColors = emptyList<Int>()
    private var lastFilter = ColorMatrixColorFilter(ColorMatrix())

    fun filter(values: SceneValues): ColorFilter {
        val colors = names.map(values::color)
        if (colors == lastColors) return lastFilter
        val matrix = FloatArray(20)
        val ground = colors.getOrElse(3) { Color.BLACK }
        for (row in 0..2) {
            val shift = 16 - 8 * row
            val base = ground shr shift and 0xFF
            colors.take(3).forEachIndexed { mark, color ->
                matrix[row * 5 + mark] = ((color shr shift and 0xFF) - base) / 255f
            }
            matrix[row * 5 + 4] = base.toFloat()
        }
        matrix[18] = 1f
        lastColors = colors
        lastFilter = ColorMatrixColorFilter(matrix)
        return lastFilter
    }

    override fun color(name: String): Int = Marks[names.indexOf(name)]
    override fun matrix(name: String): Matrix = still
    override fun number(name: String): Float = error(name)
    override fun path(name: String): Path = error(name)
    override fun text(name: String): String = error(name)

    private companion object {
        val Marks = intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.BLACK)
    }
}

/** The same place and size as this tilted matrix has around the point, but flat, which is much faster to draw. */
internal fun Matrix.flatNear(x: Float, y: Float): Matrix {
    val m = FloatArray(9)
    getValues(m)
    val depth = m[6] * x + m[7] * y + m[8]
    val toX = (m[0] * x + m[1] * y + m[2]) / depth
    val toY = (m[3] * x + m[4] * y + m[5]) / depth
    val xx = (m[0] - toX * m[6]) / depth
    val xy = (m[1] - toX * m[7]) / depth
    val yx = (m[3] - toY * m[6]) / depth
    val yy = (m[4] - toY * m[7]) / depth
    val flat = floatArrayOf(xx, xy, toX - xx * x - xy * y, yx, yy, toY - yx * x - yy * y, 0f, 0f, 1f)
    return Matrix().apply { setValues(flat) }
}
