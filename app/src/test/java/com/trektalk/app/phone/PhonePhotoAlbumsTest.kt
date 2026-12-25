package com.trektalk.app.phone

import android.app.Application
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File
import java.io.FileNotFoundException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Stands in for Android's list of photos. */
class FakeGallery : ContentProvider() {
    val entries = linkedMapOf<Long, ContentValues>()
    var refusesEntries = false
    var isFull = false
    private var count = 0L

    fun file(id: Long) = File(checkNotNull(context).cacheDir, "gallery-$id")

    override fun onCreate() = true

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        check(!refusesEntries) { "Failed to create unique file" }
        entries[++count] = ContentValues(values)
        return ContentUris.withAppendedId(uri, count)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (isFull) throw FileNotFoundException("No space left on device")
        val how = ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE
        return ParcelFileDescriptor.open(file(ContentUris.parseId(uri)), how)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        val entry = entries[ContentUris.parseId(uri)] ?: return 0
        entry.putAll(values)
        return 1
    }

    override fun delete(uri: Uri, selection: String?, args: Array<String>?) =
        if (entries.remove(ContentUris.parseId(uri)) != null) 1 else 0

    override fun query(
        uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, order: String?,
    ): Cursor {
        val names = checkNotNull(columns)
        val id = ContentUris.parseId(uri)
        return MatrixCursor(names).apply {
            entries[id]?.let { entry ->
                addRow(names.map { if (it == MediaStore.MediaColumns._ID) id else entry.getAsInteger(it) ?: 0 })
            }
        }
    }

    override fun getType(uri: Uri) = "image/jpeg"
}

/** The smallest thing that has the form of a JPEG. */
private val Jpeg = listOf(
    0xFF, 0xD8, 0xFF, 0xE0, 0, 16, 0x4A, 0x46, 0x49, 0x46, 0, 1, 1, 0, 0, 1, 0, 1, 0, 0,
    0xFF, 0xDA, 0, 8, 1, 1, 0, 0, 63, 0, 1, 2, 3, 0xFF, 0xD9,
).map { it.toByte() }.toByteArray()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class PhonePhotoAlbumsTest {
    private val gallery = Robolectric.buildContentProvider(FakeGallery::class.java).create(MediaStore.AUTHORITY).get()
    private val app = RuntimeEnvironment.getApplication()
    private val albums = PhonePhotoAlbums(app, EmptyCoroutineContext)
    private val time = LocalDateTime.parse("2026-12-10T07:05:30").atZone(ZoneId.systemDefault()).toEpochSecond()

    private suspend fun save() = albums.save("TrekTalk Sahyadri group", Jpeg, time)

    @Test
    fun `a photo stands in the album of its squad with the day it was sent`() = runTest {
        val saved = checkNotNull(save())
        val (id, entry) = gallery.entries.entries.single()
        assertEquals("Pictures/TrekTalk Sahyadri group", entry.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals("TrekTalk_20261210_070530.jpg", entry.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("image/jpeg", entry.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals(time * 1000, entry.getAsLong(MediaStore.MediaColumns.DATE_TAKEN))
        assertEquals("others can see it", 0, entry.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        val file = gallery.file(id)
        assertEquals("2026:12:10 07:05:30", ExifInterface(file.path).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        // Without it, Android forgets the date of a photo that is saved after 14 days.
        val zone = Instant.ofEpochSecond(time).atZone(ZoneId.systemDefault()).offset.id.replace("Z", "+00:00")
        assertEquals(zone, ExifInterface(file.path).getAttribute("OffsetTimeOriginal"))
        val written = file.readBytes()
        assertEquals("the photo itself is the same", Jpeg.takeLast(15), written.takeLast(15))
        assertTrue(albums.has(saved))
        assertEquals(emptyList<String>(), app.cacheDir.list().orEmpty().filter { it.startsWith("photo") })
    }

    @Test
    fun `two photos of the same second are two`() = runTest {
        assertNotEquals(save(), save())
        assertEquals(2, gallery.entries.size)
    }

    @Test
    fun `without room nothing half stays behind`() = runTest {
        gallery.isFull = true
        assertNull(save())
        assertEquals(0, gallery.entries.size)
        gallery.isFull = false
        gallery.refusesEntries = true
        assertNull(save())
    }

    @Test
    fun `a photo that was deleted or is in the bin is not there`() = runTest {
        val saved = checkNotNull(save())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            gallery.entries.values.single().put(MediaStore.MediaColumns.IS_TRASHED, 1)
            assertFalse(albums.has(saved))
        }
        gallery.entries.clear()
        assertFalse(albums.has(saved))
        assertFalse(albums.has("nonsense"))
    }
}
