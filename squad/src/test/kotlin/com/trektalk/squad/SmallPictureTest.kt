package com.trektalk.squad

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import androidx.compose.foundation.layout.size
import com.trektalk.shared.domain.squad.MAX_PICTURE_BYTES
import com.trektalk.squad.view.components.SMALL_PICTURE_BYTES
import com.trektalk.squad.view.components.smallPicture
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A picture file with much in it, so that it does not become small by itself. */
internal fun stripes(width: Int, height: Int, format: CompressFormat = CompressFormat.PNG): ByteArray {
    val dice = Random(7)
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    image.setPixels(
        IntArray(width * height) { AndroidColor.rgb(dice.nextInt(256), dice.nextInt(256), it / width % 256) }, 0, width,
        0, 0, width, height,
    )
    return ByteArrayOutputStream().also { image.compress(format, 95, it) }.toByteArray()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SmallPictureTest {
    private fun small(file: ByteArray): ByteArray? =
        runBlocking { smallPicture(ImageDecoder.createSource(ByteBuffer.wrap(file)), Dispatchers.Unconfined) }

    private fun read(file: ByteArray): Bitmap = BitmapFactory.decodeByteArray(file, 0, file.size)

    @Test
    fun `a large photo becomes a small square`() {
        val small = checkNotNull(small(stripes(1200, 700, CompressFormat.JPEG)))
        val image = read(small)
        assertTrue("${small.size} bytes", small.size <= SMALL_PICTURE_BYTES)
        assertTrue(SMALL_PICTURE_BYTES <= MAX_PICTURE_BYTES)
        assertEquals(image.width, image.height)
        assertEquals("RIFF", small.decodeToString(0, 4))
        assertEquals("WEBP", small.decodeToString(8, 12))
    }

    @Test
    fun `an easy photo keeps 256 pixels, and a tiny one is not blown up`() {
        val plain = Bitmap.createBitmap(900, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.RED) }
        val file = ByteArrayOutputStream().also { plain.compress(CompressFormat.PNG, 100, it) }.toByteArray()
        assertEquals(256, read(checkNotNull(small(file))).width)
        assertEquals(40, read(checkNotNull(small(stripes(40, 90)))).width)
    }

    @Test
    fun `the middle of the photo is kept`() {
        val image = Bitmap.createBitmap(600, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.RED) }
        for (x in 200 until 400) for (y in 0 until 200) image.setPixel(x, y, AndroidColor.BLUE)
        val file = ByteArrayOutputStream().also { image.compress(CompressFormat.PNG, 100, it) }.toByteArray()
        val small = read(checkNotNull(small(file)))
        for (x in listOf(8, small.width / 2, small.width - 8)) {
            val pixel = small.getPixel(x, small.height / 2)
            assertTrue(AndroidColor.blue(pixel) > 200 && AndroidColor.red(pixel) < 60)
        }
    }

    @Test
    fun `hidden details of the photo are gone, and it stands upright`() {
        val image = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.RED) }
        for (x in 0 until 400) for (y in 0 until 200) image.setPixel(x, y, AndroidColor.BLUE)
        val plain = ByteArrayOutputStream().also { image.compress(CompressFormat.JPEG, 95, it) }.toByteArray()
        val photo = plain.copyOf(2) + turnedWithSecret() + plain.copyOfRange(2, plain.size)
        assertTrue(photo.decodeToString().contains(SECRET))
        val small = checkNotNull(small(photo))
        for (word in listOf(SECRET, "Exif", "EXIF")) assertFalse(small.decodeToString().contains(word))
        // The photo was held upside down, so its blue half belongs below.
        val pixel = read(small).run { getPixel(width / 2, height - 20) }
        assertTrue(AndroidColor.blue(pixel) > 200 && AndroidColor.red(pixel) < 60)
    }

    /** The part of a JPEG file that says how the phone was held, and here also where. */
    private fun turnedWithSecret(): ByteArray {
        val secret = SECRET.encodeToByteArray() + 0
        val tiff = ByteBuffer.allocate(8 + 2 + 24 + 4 + secret.size)
        tiff.put("MM".encodeToByteArray()).putShort(42).putInt(8).putShort(2)
        // How it was held: upside down.
        tiff.putShort(0x0112).putShort(3).putInt(1).putShort(3).putShort(0)
        // A description.
        tiff.putShort(0x010E.toShort()).putShort(2).putInt(secret.size).putInt(38).putInt(0).put(secret)
        val body = "Exif".encodeToByteArray() + byteArrayOf(0, 0) + tiff.array()
        return byteArrayOf(0xFF.toByte(), 0xE1.toByte()) +
            ByteBuffer.allocate(2).putShort((body.size + 2).toShort()).array() + body
    }

    @Test
    fun `what is not a picture is refused`() {
        assertNull(small("this is no picture".encodeToByteArray()))
        assertNull(small(ByteArray(0)))
    }

    private companion object {
        const val SECRET = "19.1197N 73.8567E"
    }
}
