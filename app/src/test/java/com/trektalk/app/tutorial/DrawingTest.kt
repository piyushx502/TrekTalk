package com.trektalk.app.tutorial

import android.app.Application
import android.graphics.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DrawingTest {
    private val tf: (Int) -> Typeface = { if (it >= 600) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    private val stub = object : SceneValues {
        override fun number(name: String) = 1f
        override fun color(name: String) = Color.BLUE
        override fun matrix(name: String) = Matrix()
        override fun path(name: String) = Path()
        override fun text(name: String) = "15s"
    }

    @Test
    fun `tutorial xml reads and draws every layer at sample moments`() {
        val cwd = File(".").canonicalFile
        val root = if (File(cwd, "app/src/main/res/raw/tutorial.xml").isFile) cwd else cwd.parentFile
        val drawings = File(root, "app/src/main/res/raw/tutorial.xml").inputStream().use { readDrawings(it, tf) }
        assertEquals(28, drawings.size)
        val bmp = Bitmap.createBitmap(390, 844, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawings.values.forEach { d -> listOf(null, 0f, 1.5f, 4.2f).forEach { d.draw(canvas, stub, it) } }
        bmp.recycle()
    }

    @Test
    fun `motion hello moves when timed and stands still when seconds is null`() {
        val rect = "<rect x='0' y='10' width='12' height='12' fill='#000'/>"
        val a = readDrawings("<svg><g id='a'><g class='hello'>$rect</g></g></svg>".byteInputStream(), tf)
        val b = readDrawings("<svg><g id='a'>$rect</g></svg>".byteInputStream(), tf)
        fun pixels(drawing: Drawing, seconds: Float?): IntArray {
            val bitmap = Bitmap.createBitmap(40, 80, Bitmap.Config.ARGB_8888)
            drawing.draw(Canvas(bitmap), stub, seconds)
            val result = IntArray(40 * 80)
            bitmap.getPixels(result, 0, 40, 0, 0, 40, 80)
            bitmap.recycle()
            return result
        }
        assertFalse(pixels(a.getValue("a"), 0f).contentEquals(pixels(a.getValue("a"), 1.2f)))
        assertTrue(pixels(a.getValue("a"), null).contentEquals(pixels(b.getValue("a"), null)))
    }
}
