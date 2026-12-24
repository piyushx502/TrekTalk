package com.trektalk.squad

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.trektalk.squad.view.components.MountainCode
import java.util.UUID
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The code is read with the same reader as in the app. A real camera is still another matter. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class MountainCodeTest {
    @get:Rule
    val rule = createComposeRule()

    /** Every invite makes another code, so several are tried. The same ones each time. */
    private val random = Random(7)
    private var link by mutableStateOf(newLink())

    private fun newLink(): String {
        val room = UUID(random.nextLong(), random.nextLong())
        return "trektalk://join#r=$room&j=${secret()}&k=${secret()}"
    }

    private fun secret() = String(CharArray(22) { LETTERS.random(random) })

    private fun forEachCode(side: Int, check: (Bitmap) -> Unit) {
        rule.setContent { MountainCode(link, "code", Modifier.size(side.dp)) }
        repeat(CODES) {
            check(draw())
            link = newLink()
        }
    }

    private fun draw(): Bitmap {
        rule.waitForIdle()
        return rule.onNodeWithContentDescription("code").captureToImage().asAndroidBitmap()
            .copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun read(picture: Bitmap): String {
        val pixels = IntArray(picture.width * picture.height)
        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        val source = RGBLuminanceSource(picture.width, picture.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }

    /** What a camera sees of it on a grey table. */
    private fun Bitmap.seen(change: Matrix, light: Int = 255): Bitmap {
        val seen = Bitmap.createBitmap(width * 3 / 2, height * 3 / 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(seen)
        canvas.drawColor(Color.GRAY)
        canvas.translate(width / 4f, height / 4f)
        canvas.drawBitmap(this, change, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.setMatrix(null)
        canvas.drawColor(Color.argb(255 - light, 0, 0, 0))
        return seen
    }

    @Test
    fun large() = forEachCode(334) { assertEquals(link, read(it)) }

    @Test
    fun small() = forEachCode(150) { assertEquals(link, read(it)) }

    @Test
    fun dimSlantedAndTurned() = forEachCode(334) { code ->
        val side = code.width.toFloat()
        val turned = Matrix().apply { setRotate(12f, side / 2, side / 2) }
        val slanted = Matrix().apply {
            setPolyToPoly(
                floatArrayOf(0f, 0f, side, 0f, side, side, 0f, side), 0,
                floatArrayOf(side * 0.06f, side * 0.04f, side * 0.96f, 0f, side, side, 0f, side * 0.94f), 0, 4,
            )
        }
        assertEquals(link, read(code.seen(Matrix(), light = 90)))
        assertEquals(link, read(code.seen(turned)))
        assertEquals(link, read(code.seen(slanted)))
    }

    /** A drop of rain, or a reflection. */
    @Test
    fun partlyHidden() = forEachCode(334) {
        val code = it.copy(Bitmap.Config.ARGB_8888, true)
        val side = code.width
        Canvas(code).drawCircle(side * 0.6f, side * 0.6f, side * 0.07f, Paint().apply { color = Color.WHITE })
        assertEquals(link, read(code))
    }

    private companion object {
        const val CODES = 40
        val LETTERS = ('a'..'z') + ('A'..'Z') + ('0'..'9')
    }
}
