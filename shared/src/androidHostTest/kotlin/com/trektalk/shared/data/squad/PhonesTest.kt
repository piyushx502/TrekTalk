package com.trektalk.shared.data.squad

import android.app.Application
import android.content.ContextWrapper
import androidx.room.Room
import com.trektalk.shared.data.chat.ChatCenter
import com.trektalk.shared.data.chat.loadsPhotos
import com.trektalk.shared.data.phone.FakeTextSender
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.sos.EmergencyTexts
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.voice.Loudness
import com.trektalk.shared.data.voice.Loudspeaker
import com.trektalk.shared.data.voice.Microphone
import com.trektalk.shared.data.voice.SoundTurns
import com.trektalk.shared.data.voice.Voice
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.storage.SecretBox
import com.trektalk.shared.storage.SharedPreferencesSettings
import com.trektalk.shared.storage.TrekDatabase
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Every packet is different, so a test can tell which ones were heard. */
class FakeMicrophone(private val name: String) : Microphone {
    var isBroken = false
    var isInCall = false
    var failAfter = Int.MAX_VALUE

    /** Makes every packet this large, if it is not 0. */
    var packetBytes = 0
    val spoken = mutableListOf<OpusPacket>()

    override fun level() = 0.5f

    override fun record(keepGoing: () -> Boolean) = flow {
        if (isBroken) throw IOException("in use")
        var count = 0
        while (keepGoing() && !isInCall) {
            delay(20)
            if (count++ >= failAfter) throw IOException("stopped")
            val words = "$name ${spoken.size}".toByteArray()
            emit(OpusPacket(words.copyOf(maxOf(words.size, packetBytes))).also { spoken += it })
        }
    }
}

class FakeLoudspeaker : Loudspeaker {
    var isInCall = false
    val heard = mutableListOf<OpusPacket>()
    var finished = 0
    var cutOff = 0

    override suspend fun play(packets: List<OpusPacket>): Boolean {
        if (isInCall) return false
        heard += packets
        delay(packets.size * 20L)
        return true
    }

    override suspend fun finish() {
        finished++
    }

    override suspend fun cutOff() {
        cutOff++
    }
}

/** Every recording looks like a slope that ends at its number of packets. */
object FakeLoudness : Loudness {
    override suspend fun bars(packets: List<OpusPacket>, count: Int) = List(count) { it / (count - 1f) }
}

/** Gives a test several phones that share a pretend server and a pretend clock. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
abstract class PhonesTest {
    private object PlainBox : SecretBox {
        override fun lock(text: String) = "locked:" + text.reversed()
        override fun unlock(locked: String) = locked.removePrefix("locked:").reversed()
    }

    private val start = START.epochSeconds
    private val databases = mutableListOf<TrekDatabase>()

    @After
    fun close() = databases.forEach { it.close() }

    protected inner class Phone(
        private val scope: TestScope, server: FakeServer, val userName: String,
    ) {
        /** How many seconds the clock of this phone is fast. */
        var clockError = 0L
        val now = { start + scope.currentTime / 1000 + clockError }
        val active = MutableStateFlow(true)
        val isVisible = MutableStateFlow(true)
        val isRecording = MutableStateFlow(false)
        val server = server.Phone("user-$userName")

        // Every phone needs its own preferences.
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSharedPreferences(file: String, mode: Int) =
                super.getSharedPreferences("$userName-$file", mode)
        }
        val settings = SharedPreferencesSettings(context)
        val store = SquadStore(settings, PlainBox)
        val appSettings = AppSettings(settings)
        var ownPicture = OwnPicture(settings)
            private set

        var zone: TimeZone = TimeZone.UTC

        /** On Wi-Fi. */
        val isFree = MutableStateFlow(true)
        val textSender = FakeTextSender()
        val database = Room.inMemoryDatabaseBuilder(context, TrekDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor(Runnable::run).setTransactionExecutor(Runnable::run).build()
            .also { databases += it }
        private var app = newScope()
        val microphone = FakeMicrophone(userName)
        val loudspeaker = FakeLoudspeaker()
        lateinit var turns: SoundTurns
        lateinit var voice: Voice
        lateinit var map: SquadMap
        lateinit var sos: SosCenter
        lateinit var texts: EmergencyTexts
        lateinit var chat: ChatCenter
        lateinit var treks: SquadTreks

        /** Where this phone thinks it is. */
        var point: TrackPoint? = null
        var squads = open().also { it.setName(userName) }

        private fun newScope() = scope.backgroundScope.coroutineContext.let {
            CoroutineScope(it + Job(it.job))
        }

        private fun open(): SquadRepository {
            turns = SoundTurns()
            voice = Voice(
                microphone, loudspeaker, turns, database, store, {
                    squads
                }, app, EmptyCoroutineContext, now, { scope.currentTime },
            )
            map = SquadMap(database, { squads }, app, { 50 }) { sos.own.value?.squads.orEmpty().map { it.roomId } }
            texts = EmergencyTexts(
                settings, textSender, database.sosDao(), { store.emergencyContacts }, { point }, app,
                EmptyCoroutineContext, now,
            )
            sos = SosCenter(
                database, { squads }, store::senderId, app, EmptyCoroutineContext, { point }, { 50 },
                isRecording, now, texts,
            )
            chat = ChatCenter(
                database, { squads }, store, app, EmptyCoroutineContext, isRecording, FakeLoudness,
                loadsPhotos(appSettings.photoLoading, isFree), now, { zone },
            )
            treks = SquadTreks(database, { squads }, store, app, EmptyCoroutineContext, isRecording, now)
            return SquadRepository(
                server, server, database, store, app, active, EmptyCoroutineContext, { 50 },
                SquadListeners(voice, map, sos, chat, treks), isRecording, now, isVisible, ownPicture.bytes,
            )
        }

        /** The app is closed by Android and opened again. */
        fun restart() {
            app.cancel()
            scope.runCurrent()
            app = newScope()
            ownPicture = OwnPicture(settings)
            squads = open()
            scope.runCurrent()
        }

        fun at(latitude: Double, secondsAgo: Long = 0) =
            TrackPoint(0, 0, (now() - secondsAgo) * 1000, latitude, 77.0, 5f, null, 1f, 90f)

        /** For tests with one squad. */
        suspend fun summary() = squads.summaries.first().singleOrNull()
        suspend fun inSquad(roomId: String) = squads.summaries.first().single { it.roomId == roomId }
        suspend fun invite() = checkNotNull(summary()).invite
        suspend fun members() = summary()?.members.orEmpty().associateBy { it.name }
        suspend fun silence(name: String) = now() - checkNotNull(members().getValue(name).lastSeen)
        suspend fun roles() = members().mapValues { it.value.role }
        suspend fun ownRole() = checkNotNull(summary()).role
        suspend fun link() = summary()?.link
        suspend fun requests() = summary()?.requests.orEmpty()
        suspend fun accept(request: JoinRequest) = squads.accept(roomId(), request)
        suspend fun decline(request: JoinRequest) = squads.decline(roomId(), request)
        suspend fun leave() = squads.leave(roomId())
        suspend fun create(name: String = "Friends") = squads.create(name, 2).problem
        private fun roomId() = squads.roomIds.single()

        /** Records a trek with the only squad. */
        fun trekTogether() {
            squads.chooseCompany(TrekCompany.OneSquad(roomId()))
            isRecording.value = true
        }
        fun squad() = store.loadAll().singleOrNull()
        fun key() = checkNotNull(squad()).squadKeys.maxBy { it.key }.value
    }

    protected fun TestScope.server() = FakeServer { currentTime / 1000 }

    protected suspend fun TestScope.creator(server: FakeServer): Phone {
        val asha = Phone(this, server, "Asha")
        assertNull(asha.create())
        runCurrent()
        return asha
    }

    protected suspend fun TestScope.letIn(phone: Phone, by: Phone, invite: Invite) {
        assertNull(phone.squads.ask(invite))
        by.squads.setWatching(Watching(roomId = invite.roomId))
        advanceTimeBy(31_000)
        assertNull(by.squads.accept(invite.roomId, by.inSquad(invite.roomId).requests.single()))
        by.squads.setWatching(Watching())
        advanceTimeBy(31_000)
        assertEquals(LinkState.Connected, phone.inSquad(invite.roomId).link)
    }

    protected suspend fun TestScope.squadOf(server: FakeServer, vararg names: String): List<Phone> {
        val asha = creator(server)
        return listOf(asha) + names.map { name ->
            Phone(this, server, name).also { letIn(it, asha, asha.invite()) }
        }
    }

    /** From now on [what] cannot be saved, as with full storage. */
    protected fun Phone.fillStorage(what: String) = database.openHelper.writableDatabase.execSQL(
        "CREATE TRIGGER full_storage BEFORE $what BEGIN SELECT RAISE(ABORT, 'full'); END",
    )

    protected fun Phone.freeStorage() = database.openHelper.writableDatabase.execSQL("DROP TRIGGER full_storage")
}
