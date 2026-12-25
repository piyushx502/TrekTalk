package com.trektalk.shared.storage

import android.app.Application
import androidx.room.Room
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageReceiver
import com.trektalk.shared.domain.message.MessageSender
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceiveResult
import com.trektalk.shared.domain.trek.TrackingMode
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MessageStorageTest {
    private val now = 1_800_000_000L
    private val crypto = MessageCrypto(ByteArray(16) { 1 })
    private val text = Content.Text("hello")

    private fun open() = Room.databaseBuilder(RuntimeEnvironment.getApplication(), TrekDatabase::class.java, "test.db")
        .allowMainThreadQueries().build()

    private var database: TrekDatabase? = null
    private fun database() = database ?: open().also { database = it }

    private fun restart() {
        database().close()
        database = null
    }

    private fun receive(message: ByteArray, at: Long = now, handle: () -> Unit = {}) =
        MessageReceiver(crypto, 200, StoredAcceptedMessages(database())).receive(message, at) {
            handle()
        }

    @After
    fun close() = restart()

    @Test
    fun `a copy is ignored after a restart`() {
        val message = MessageSender(crypto, 100, 1).seal(text, now)
        assertEquals(ReceiveResult.Accepted, receive(message))
        restart()
        assertEquals(ReceiveResult.Duplicate, receive(message))
    }

    @Test
    fun `cleaning up never lets a copy back in`() {
        val message = MessageSender(crypto, 100, 1).seal(text, now)
        assertEquals(ReceiveResult.Accepted, receive(message))
        val limit = now + 48 * 3600
        StoredAcceptedMessages(database()).forgetOld(limit)
        assertEquals(ReceiveResult.Duplicate, receive(message, at = limit))
        StoredAcceptedMessages(database()).forgetOld(limit + 1)
        assertEquals(ReceiveResult.TooOld, receive(message, at = limit + 1))
    }

    @Test
    fun `a message is not used up if saving it fails`() {
        val message = MessageSender(crypto, 100, 1).seal(text, now)
        assertThrows(IllegalStateException::class.java) { receive(message) { error("disk full") } }
        assertEquals(ReceiveResult.Accepted, receive(message))
    }

    @Test
    fun `waiting messages survive a restart in order, per squad`() {
        fun add(squad: String, byte: Byte) = database().messageDao().addToOutbox(
            OutboxMessage(squadId = squad, type = MessageType.Sos.code, createdAt = now, message = byteArrayOf(byte)),
        )
        val first = add("a", 1)
        add("b", 2)
        add("a", 3)
        restart()
        database().messageDao().removeFromOutbox(first)
        assertArrayEquals(byteArrayOf(3), database().messageDao().outbox("a").single().message)
        assertArrayEquals(byteArrayOf(2), database().messageDao().outbox("b").single().message)
    }

    @Test
    fun `every type waits in the lane that belongs to it`() {
        val dao = database().messageDao()
        for (type in MessageType.entries) {
            val id = dao.addToOutbox(
                OutboxMessage(squadId = "a", type = type.code, createdAt = now, message = byteArrayOf(1)),
            )
            for (knowsPhotos in listOf(true, false)) {
                val lanes = Lane.entries.filter { dao.nextInOutbox("a", it, knowsPhotos) != null }
                assertEquals("$type", listOf(Lane.of(type.code, knowsPhotos)), lanes)
            }
            dao.removeFromOutbox(id)
        }
    }

    @Test
    fun `updating from any earlier version keeps every trek and point`() {
        val files = checkNotNull(File("schemas/com.trektalk.shared.storage.TrekDatabase").listFiles())
        val versions = files.map { it.nameWithoutExtension.toInt() }.sorted()
        assertEquals((1..versions.last()).toList(), versions)
        for (version in versions) {
            updateFrom(version)
            restart()
            RuntimeEnvironment.getApplication().deleteDatabase("test.db")
        }
    }

    private fun updateFrom(version: Int) = runBlocking {
        val schema = JSONObject(File("schemas/com.trektalk.shared.storage.TrekDatabase/$version.json").readText())
            .getJSONObject("database")
        val context = RuntimeEnvironment.getApplication()
        context.openOrCreateDatabase("test.db", 0, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                val name = table.getString("tableName")
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = table.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL(
                "INSERT INTO treks (id, startedAt, endedAt, mode) " +
                    "VALUES (1, 10, 90, 'Performance'), (2, 100, NULL, 'Endurance')",
            )
            for (i in 1..500) {
                old.execSQL(
                    "INSERT INTO track_points (trekId, time, latitude, longitude) " +
                        "VALUES (${1 + i % 2}, $i, 30.5, 77.25)",
                )
            }
            old.version = version
        }

        val dao = database().trekDao()
        assertEquals(listOf(TrekEntity(1, 10, 90, TrackingMode.Performance)), dao.observeFinished().first())
        assertEquals(TrekEntity(2, 100, null, TrackingMode.Endurance), dao.findUnfinished())
        val points = dao.observePoints(1).first() + dao.observePoints(2).first()
        assertEquals((1L..500L).toSet(), points.map { it.time }.toSet())
        assertEquals(setOf(30.5 to 77.25), points.map { it.latitude to it.longitude }.toSet())
        assertEquals(ReceiveResult.Accepted, receive(MessageSender(crypto, 100, 1).seal(text, now)))
    }
}
