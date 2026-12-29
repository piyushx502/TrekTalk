package com.trektalk.shared.storage

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.voice.RecordingState
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** An update of the app must keep what is on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UpgradeTest {
    private val context = RuntimeEnvironment.getApplication()

    /** Makes an empty database like an older version of the app did. */
    private fun old(version: Int, name: String): SQLiteDatabase {
        val file = File("schemas/${TrekDatabase::class.java.name}/$version.json")
        val schema = JSONObject(file.readText()).getJSONObject("database")
        val database = context.openOrCreateDatabase(name, 0, null)
        val tables = schema.getJSONArray("entities")
        for (i in 0 until tables.length()) {
            val table = tables.getJSONObject(i)
            val indices = table.optJSONArray("indices")
            val commands = listOf(table.getString("createSql")) +
                (0 until (indices?.length() ?: 0)).map { indices!!.getJSONObject(it).getString("createSql") }
            for (command in commands) {
                database.execSQL(command.replace("\${TABLE_NAME}", table.getString("tableName")))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) database.execSQL(setup.getString(i))
        database.version = version
        return database
    }

    @Test
    fun `treks and squads of every older version stay`() = runBlocking {
        for (version in 1..9) {
            val name = "old$version.db"
            old(version, name).use {
                it.execSQL("INSERT INTO treks (id, startedAt, endedAt, mode) VALUES (3, 1000, 2000, 'Endurance')")
            }
            val database = Room.databaseBuilder(context, TrekDatabase::class.java, name)
                .allowMainThreadQueries().build()
            assertEquals("version $version", 3L, database.trekDao().observeFinished().first().single().id)
            val cards = database.squadCardDao()
            cards.add(SquadCard("room", 5))
            cards.setPinned("room", true)
            assertEquals(true, cards.observeAll().first().single().isPinned)
            database.close()
        }
    }

    @Test
    fun `the update to SOS lines keeps an SOS that goes on, and the chat gets its line`() = runBlocking {
        old(9, "lines.db").use {
            it.execSQL(
                "INSERT INTO sos_alerts (roomId, senderId, sosId, name, time, alarmUntil, seen, answered, closed) " +
                    "VALUES ('room', 7, 8, 'Ravi', 1000, 0, 1, 1, 0)",
            )
        }
        val database = Room.databaseBuilder(context, TrekDatabase::class.java, "lines.db")
            .allowMainThreadQueries().build()
        assertEquals("Ravi", database.sosDao().allAlerts().single().name)
        val dao = database.sosLineDao()
        dao.refresh(listOf("room"), after = 0, now = 1100)
        assertEquals(
            SosLine(SosLineRow("room", 7, 8, false, "Ravi", 1000, 1000), canOpen = true), dao.lines("room", 0).single(),
        )
        database.close()
    }

    @Test
    fun `the update to one trek for the squad keeps a running trek`() = runBlocking {
        old(11, "treks.db").use {
            it.execSQL(
                "INSERT INTO chat_rooms (roomId, draft, isReadDue, isOnTrek, knowsMembers) " +
                    "VALUES ('room', '', 0, 1, 1)",
            )
        }
        val database = Room.databaseBuilder(context, TrekDatabase::class.java, "treks.db")
            .allowMainThreadQueries().build()
        assertEquals(listOf("room"), database.chatDao().roomsOnTrek())
        assertEquals(emptyList<TrekNoteRow>(), database.trekNoteDao().all("room"))
        database.close()
    }

    @Test
    fun `the update to photos keeps the chat`() = runBlocking {
        old(8, "photos.db").use {
            it.execSQL(
                "INSERT INTO chat_messages (roomId, senderId, session, seq, kind, time, deleteAt, isMine, state, " +
                    "text, lengthMillis, heard, isRead, isDeleted) " +
                    "VALUES ('room', 7, 1, 2, 'Text', 100, 200, 0, 'Here', " +
                    "'Hello', 0, 'New', 0, 0)",
            )
            it.execSQL(
                "INSERT INTO chat_words (roomId, senderId, session, seq, words) VALUES ('room', 7, 1, 2, 'hello')",
            )
            it.execSQL(
                "INSERT INTO chat_rooms (roomId, draft, isReadDue, isOnTrek, knowsMembers) " +
                    "VALUES ('room', 'Half', 0, 0, 1)",
            )
            it.execSQL(
                "INSERT INTO outbox (id, squadId, type, createdAt, message, tried) " +
                    "VALUES (4, 'room', 9, 100, x'01', 0)",
            )
        }
        val database = Room.databaseBuilder(context, TrekDatabase::class.java, "photos.db")
            .allowMainThreadQueries().build()
        val dao = database.chatDao()
        val line = dao.search("hell", "", "", now = 150, most = 5).single()
        assertEquals(listOf("Hello", null, null), listOf(line.row.text, line.photo, line.place))
        assertEquals(ChatRoom("room", "Half", knowsMembers = true), dao.room("room"))
        assertEquals(4L, database.messageDao().nextInOutbox("room", Lane.Written)?.id)
        dao.add(ChatPhotoRow("room", line.row.id, 10, 20, 3, "id", jpeg = byteArrayOf(1, 2, 3)))
        assertEquals(PhotoLine(10, 20, 3, "id", isGone = false, isHere = true), dao.lines("room", 150).single().photo)
        dao.delete("room", line.row.id)
        assertEquals("it goes away with its message", null, dao.photo("room", line.row.id))
        database.close()
    }

    @Test
    fun `the update to the chat keeps looks, talks, waiting messages and known copies`() = runBlocking {
        old(7, "chat.db").use {
            it.execSQL(
                "INSERT INTO squad_cards " +
                    "(roomId, lastEvent, name, color, pictureVersion, picture, isPinned, isMuted) " +
                    "VALUES ('room', 5, 'Hampta', 3, 2, x'0102', 1, 1)",
            )
            it.execSQL(
                "INSERT INTO members (roomId, userId, senderId, name, role) " +
                    "VALUES ('room', 'u', 7, 'Ravi', 'Member')",
            )
            it.execSQL(
                "INSERT INTO voice_messages (roomId, senderId, talkId, name, time, lengthMillis, sound, state) " +
                    "VALUES ('room', 7, 8, 'Ravi', 100, 2000, x'0001', 'New')",
            )
            it.execSQL(
                "INSERT INTO outbox (id, squadId, type, createdAt, message) VALUES (4, 'room', 5, 100, x'01')",
            )
            it.execSQL("INSERT INTO accepted_messages (senderId, session, seq, time) VALUES (7, 1, 2, 1000000)")
        }
        val database = Room.databaseBuilder(context, TrekDatabase::class.java, "chat.db")
            .allowMainThreadQueries().build()
        val card = checkNotNull(database.squadCardDao().find("room"))
        val look = listOf(card.name, card.color, card.pictureVersion, card.isPinned, card.isMuted)
        assertEquals(listOf("Hampta", 3, 2, true, true), look)
        assertEquals("Ravi", database.memberDao().all("room").single().name)
        assertEquals(RecordingState.New, database.voiceDao().state("room", 7, 8))
        val waiting = checkNotNull(database.messageDao().takeFromOutbox("room", Lane.Urgent))
        assertEquals(4L to false, waiting.id to waiting.tried)
        val accepted = StoredAcceptedMessages(database)
        fun isNew() = accepted.ifNew(MessageId(7, 1, 2), 1_000_000, KEEP_CHAT_SECONDS) {}
        accepted.forgetOld(1_000_000 + KEEP_CHAT_SECONDS)
        assertEquals("a copy cannot come back as long as the server may have it", false, isNew())
        accepted.forgetOld(1_000_001 + KEEP_CHAT_SECONDS)
        assertEquals(true, isNew())
        assertEquals(0, database.chatDao().count("room", 0))
        database.close()
    }
}
