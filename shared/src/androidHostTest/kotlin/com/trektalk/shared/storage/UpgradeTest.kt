package com.trektalk.shared.storage

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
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
        for (version in 1..6) {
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
}
