package com.trektalk.shared.data.push

import android.app.Application
import com.trektalk.shared.data.push.Notice.Photos.Until
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.storage.SharedPreferencesSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val FAMILY = "11111111-1111-4111-8111-111111111111"
private const val FRIENDS = "22222222-2222-4222-8222-222222222222"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PhotoWarningsTest {
    private val zone = TimeZone.of("Asia/Kolkata")
    private val board = FakeBoard()
    private val settings = SharedPreferencesSettings(RuntimeEnvironment.getApplication())
    private val photos = MutableStateFlow(emptyList<ExpiringPhotos>())
    private val squads = MutableStateFlow(listOf(squad(FAMILY, "Family"), squad(FRIENDS, "Friends")))
    private val visible = MutableStateFlow(false)
    private var allowed = true
    private var time = at(11, "10:00")
    private var planned: Long? = null
    private var app: CoroutineScope? = null
    private lateinit var warnings: PhotoWarnings

    private fun at(day: Int, time: String) =
        LocalDateTime.parse("2026-12-${day}T$time").toInstant(zone).epochSeconds

    private fun squad(roomId: String, name: String, isMuted: Boolean = false) =
        SquadSummary(roomId, Invite(roomId, ByteArray(16), ByteArray(16)), SquadLook(name, 1), isMuted = isMuted)

    /** Also a new start after the app was closed. */
    private fun TestScope.start() {
        app?.cancel()
        val scope = backgroundScope.coroutineContext.let { CoroutineScope(it + Job(it.job)) }
        app = scope
        warnings = PhotoWarnings(
            photos, squads, visible, { allowed }, settings, board, { planned = it }, scope, { time }, { zone },
        )
        runCurrent()
    }

    private suspend fun lookAt(day: Int, clock: String) {
        time = at(day, clock)
        warnings.look()
    }

    private fun shown() = board.all.values.map { it as Notice.Photos }

    @Test
    fun `it says how many are deleted tomorrow, once, also after a new start`() = runTest {
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "09:30")))
        start()
        assertEquals(listOf(Notice.Photos(FAMILY, "Family", 4, Until.Tomorrow)), shown())
        assertEquals(Manner.Normal, board.log.single().second)
        assertEquals(at(11, "12:00"), planned)

        board.wipeAway()
        start()
        lookAt(11, "18:00")
        assertEquals(emptyList<Notice>(), shown())
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "09:30"), today = 4))
        lookAt(12, "09:00")
        assertEquals(listOf(Notice.Photos(FAMILY, "Family", 4, Until.Today)), shown())
    }

    @Test
    fun `it never says today for photos of tomorrow`() = runTest {
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(11, "15:00"), today = 1))
        start()
        assertEquals(listOf(Notice.Photos(FAMILY, "Family", 4, Until.ByTomorrow)), shown())
        // The one of today is gone.
        photos.value = listOf(ExpiringPhotos(FAMILY, 3, at(12, "15:00")))
        lookAt(11, "15:00:01")
        assertEquals(listOf(Notice.Photos(FAMILY, "Family", 3, Until.Tomorrow)), shown())
        assertEquals("one sound", 1, board.log.count { it.second == Manner.Normal })
    }

    @Test
    fun `each squad has its own, and a muted one makes no sound`() = runTest {
        squads.value = listOf(squad(FAMILY, "Family", isMuted = true), squad(FRIENDS, "Friends"))
        photos.value = listOf(ExpiringPhotos(FAMILY, 1, at(12, "09:30")), ExpiringPhotos(FRIENDS, 2, at(12, "08:00")))
        start()
        assertEquals(
            mapOf("Family" to Manner.Quiet, "Friends" to Manner.Normal),
            board.log.associate { (it.first as Notice.Photos).squad to it.second },
        )
    }

    @Test
    fun `it changes quietly, and goes away when all are saved`() = runTest {
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "09:30")))
        start()
        photos.value = listOf(ExpiringPhotos(FAMILY, 1, at(12, "09:40")))
        runCurrent()
        assertEquals(1, shown().single().count)
        assertEquals(Manner.Quiet, board.log.last().second)
        photos.value = emptyList()
        runCurrent()
        assertEquals(emptyList<Notice>(), shown())
    }

    @Test
    fun `it goes away when the photos are gone or the squad is left`() = runTest {
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(11, "11:00")), ExpiringPhotos(FRIENDS, 1, at(12, "09:00")))
        start()
        assertEquals("then the text is wrong", at(11, "11:00") + 1, planned)
        lookAt(11, "11:00:01")
        assertEquals(listOf(FRIENDS), shown().map { it.roomId })
        squads.value = listOf(squad(FAMILY, "Family"))
        runCurrent()
        assertEquals(emptyList<Notice>(), shown())
    }

    @Test
    fun `in the night it waits, unless the morning is too late`() = runTest {
        time = at(11, "22:00")
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "21:30")), ExpiringPhotos(FRIENDS, 1, at(12, "06:00")))
        start()
        assertEquals(listOf(FRIENDS), shown().map { it.roomId })
        assertEquals(Manner.Quiet, board.log.single().second)
        lookAt(12, "09:00")
        assertEquals(listOf(FAMILY), shown().map { it.roomId })
        assertEquals(Manner.Normal, board.log.last().second)
    }

    @Test
    fun `at midnight tomorrow becomes today, without a sound`() = runTest {
        time = at(11, "20:00")
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "19:00")))
        start()
        assertEquals(at(12, "00:00"), planned)
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "19:00"), today = 4))
        lookAt(12, "00:00")
        assertEquals(Until.Today, shown().single().until)
        assertEquals(Manner.Quiet, board.log.last().second)
    }

    @Test
    fun `what Android does not show does not count as told`() = runTest {
        allowed = false
        photos.value = listOf(ExpiringPhotos(FAMILY, 4, at(12, "09:30")))
        start()
        assertEquals(emptyList<Notice>(), shown())
        allowed = true
        lookAt(11, "12:00")
        assertEquals(1, shown().size)
    }

    @Test
    fun `without a squad the phone is not woken`() = runTest {
        squads.value = emptyList()
        start()
        assertEquals(null, planned)
        squads.value = listOf(squad(FAMILY, "Family"))
        runCurrent()
        assertEquals(at(11, "12:00"), planned)
    }
}
