package com.trektalk.squad

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import com.trektalk.shared.domain.chat.MAX_PHOTO_BYTES
import com.trektalk.shared.domain.chat.MAX_PHOTO_SIDE
import com.trektalk.squad.view.components.AIMED_PHOTO_BYTES
import com.trektalk.squad.view.components.SmallPhoto
import com.trektalk.squad.view.components.readPicture
import com.trektalk.squad.view.components.sendablePhoto
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal const val PLACE = "19.1197N 73.8567E"

/** The kinds of the parts that stand before the colours in a JPEG file. */
internal fun ByteArray.parts(): List<Int> = buildList {
    var at = 2
    // Without the name, it would be the size of the list that is being built.
    while (at + 4 <= this@parts.size) {
        val kind = this@parts[at + 1].toInt() and 0xFF
        add(kind)
        if (kind == 0xDA) break
        at += 2 + ((this@parts[at + 2].toInt() and 0xFF) shl 8) + (this@parts[at + 3].toInt() and 0xFF)
    }
}

/** The part of a JPEG file that says how the phone was held and where it was. */
internal fun facts(held: Int): ByteArray {
    val place = PLACE.encodeToByteArray() + 0
    val tiff = ByteBuffer.allocate(8 + 2 + 36 + 4 + place.size + 2 + 12 + 4)
    val placeAt = 8 + 2 + 36 + 4
    val gpsAt = placeAt + place.size
    tiff.put("MM".encodeToByteArray()).putShort(42).putInt(8).putShort(3)
    tiff.putShort(0x010E.toShort()).putShort(2).putInt(place.size).putInt(placeAt)
    tiff.putShort(0x0112).putShort(3).putInt(1).putShort(held.toShort()).putShort(0)
    tiff.putShort(0x8825.toShort()).putShort(4).putInt(1).putInt(gpsAt)
    tiff.putInt(0).put(place)
    // North or south.
    tiff.putShort(1).putShort(1).putShort(2).putInt(2).put(byteArrayOf('N'.code.toByte(), 0, 0, 0)).putInt(0)
    val body = "Exif".encodeToByteArray() + byteArrayOf(0, 0) + tiff.array()
    return byteArrayOf(0xFF.toByte(), 0xE1.toByte()) +
        ByteBuffer.allocate(2).putShort((body.size + 2).toShort()).array() + body
}

/** So large it says it is. Nothing else in the file changes. */
internal fun ByteArray.withSize(width: Int, height: Int): ByteArray = clone().also {
    var at = 2
    while (it[at + 1].toInt() and 0xFF !in 0xC0..0xC2) {
        at += 2 + ((it[at + 2].toInt() and 0xFF) shl 8) + (it[at + 3].toInt() and 0xFF)
    }
    ByteBuffer.wrap(it).putShort(at + 5, height.toShort()).putShort(at + 7, width.toShort())
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SendablePhotoTest {
    private fun small(file: ByteArray): SmallPhoto? =
        runBlocking { sendablePhoto(ImageDecoder.createSource(ByteBuffer.wrap(file)), Dispatchers.Unconfined) }

    private fun SmallPhoto.read(): Bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)

    private fun Bitmap.file(format: CompressFormat): ByteArray =
        ByteArrayOutputStream().also { compress(format, 95, it) }.toByteArray()

    /** Blue above and red below. */
    private fun halves(width: Int, height: Int): Bitmap {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val colors = IntArray(width * height) { if (it / width < height / 2) AndroidColor.BLUE else AndroidColor.RED }
        image.setPixels(colors, 0, width, 0, 0, width, height)
        return image
    }

    private fun isBlue(color: Int) = AndroidColor.blue(color) > 200 && AndroidColor.red(color) < 60
    private fun isRed(color: Int) = AndroidColor.red(color) > 200 && AndroidColor.blue(color) < 60

    @Test
    fun `the hardest photo fits, and says how large it is`() {
        for (format in listOf(CompressFormat.JPEG, CompressFormat.PNG)) {
            val small = checkNotNull(small(stripes(2_600, 1_900, format)))
            val image = small.read()
            assertTrue("${small.jpeg.size} bytes", small.jpeg.size <= AIMED_PHOTO_BYTES)
            assertTrue(AIMED_PHOTO_BYTES < MAX_PHOTO_BYTES)
            assertEquals(small.width to small.height, image.width to image.height)
            assertTrue(maxOf(image.width, image.height) in 320..MAX_PHOTO_SIDE)
            assertEquals(2_600f / 1_900, small.width.toFloat() / small.height, 0.01f)
            // A JPEG file.
            assertEquals(listOf(0xFF, 0xD8, 0xFF), small.jpeg.take(3).map { it.toInt() and 0xFF })
        }
    }

    @Test
    fun `an easy photo keeps 1280 dots, and a tiny one is not blown up`() {
        val easy = checkNotNull(small(halves(4_000, 3_000).file(CompressFormat.JPEG)))
        assertEquals(1_280 to 960, easy.width to easy.height)
        val tiny = checkNotNull(small(stripes(3, 2)))
        assertEquals(3 to 2, tiny.width to tiny.height)
        val one = checkNotNull(small(stripes(1, 1)))
        assertEquals(1 to 1, one.width to one.height)
    }

    @Test
    fun `very long pictures keep at least one dot across`() {
        val high = checkNotNull(small(stripes(1, 10_000)))
        assertEquals(1 to 1_280, high.width to high.height)
        val wide = checkNotNull(small(stripes(10_000, 1)))
        assertEquals(1_280 to 1, wide.width to wide.height)
        val screenshot = checkNotNull(small(stripes(400, 6_000)))
        assertEquals(1_280, screenshot.height)
        assertTrue(screenshot.jpeg.size <= MAX_PHOTO_BYTES)
    }

    @Test
    fun `what is see-through becomes white`() {
        val image = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        for (x in 0 until 150) for (y in 0 until 200) image.setPixel(x, y, AndroidColor.BLUE)
        for (format in listOf(CompressFormat.PNG, CompressFormat.WEBP_LOSSLESS)) {
            val small = checkNotNull(small(image.file(format))).read()
            assertTrue(isBlue(small.getPixel(40, 100)))
            val other = small.getPixel(260, 100)
            for (part in listOf(AndroidColor.red(other), AndroidColor.green(other), AndroidColor.blue(other))) {
                assertTrue("$part", part > 245)
            }
        }
    }

    @Test
    fun `the place and every other hidden fact are gone, and the photo stands upright`() {
        // Turned by 180 degrees, and by 90 degrees clockwise.
        for ((held, turned) in listOf(3 to false, 6 to true)) {
            val plain = halves(400, 300).file(CompressFormat.JPEG)
            val photo = plain.copyOf(2) + facts(held) + plain.copyOfRange(2, plain.size)
            assertTrue(photo.decodeToString().contains(PLACE))
            val small = checkNotNull(small(photo))
            val text = small.jpeg.decodeToString()
            for (word in listOf(PLACE, "Exif", "EXIF", "GPS", "http")) assertFalse(word, text.contains(word))
            // No part that a file keeps such facts in: APP1 with Exif or XMP, APP13, or a comment.
            assertTrue(small.jpeg.parts().none { it == 0xE1 || it == 0xED || it == 0xFE })
            val image = small.read()
            if (turned) {
                assertEquals(300 to 400, small.width to small.height)
                assertTrue(isBlue(image.getPixel(280, 200)) && isRed(image.getPixel(20, 200)))
            } else {
                assertEquals(400 to 300, small.width to small.height)
                assertTrue(isRed(image.getPixel(200, 20)) && isBlue(image.getPixel(200, 280)))
            }
        }
    }

    @Test
    fun `what is damaged or no picture is refused`() {
        val good = stripes(900, 700, CompressFormat.JPEG)
        assertNotNull(small(good))
        assertNull(small(good.copyOf(good.size / 3)))
        assertNull(small(stripes(300, 300).copyOf(2_000)))
        assertNull(small("this is no picture".encodeToByteArray()))
        assertNull(small(ByteArray(0)))
    }

    /** It says that it has 60,000 dots on each side, and has nothing in it. */
    @Test
    fun `a file that would fill the memory is refused`() {
        val file = stripes(10, 10)
        ByteBuffer.wrap(file).putInt(16, 60_000).putInt(20, 60_000)
        val check = java.util.zip.CRC32().apply { update(file, 12, 17) }.value.toInt()
        ByteBuffer.wrap(file).putInt(29, check)
        assertNull(small(file))
    }

    /** Another member decides what stands in a file, so it can say that it is far larger than a photo of this app. */
    @Test
    fun `a received file that says it is huge is never read`() = runBlocking {
        val good = stripes(400, 300, CompressFormat.JPEG)
        assertEquals(400, readPicture(good, 400, 300)?.width)
        for ((width, height) in listOf(65_535 to 65_535, 1_281 to 1, 1 to 65_535)) {
            assertNull(readPicture(good.withSize(width, height), 400, 300))
        }
        // In the largest size that is allowed, half of it is missing. What comes of it does not matter.
        readPicture(good.withSize(1_280, 1_280), 400, 300)
        assertNull(readPicture(good.copyOf(300), 400, 300))
        assertNull(readPicture(ByteArray(0), 400, 300))
        // The app shows it small, whatever it says.
        val small = checkNotNull(readPicture(stripes(1_280, 960, CompressFormat.JPEG), 200, 150))
        assertEquals(200 to 150, small.width to small.height)
    }
}
