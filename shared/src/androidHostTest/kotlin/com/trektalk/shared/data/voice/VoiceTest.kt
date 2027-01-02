package com.trektalk.shared.data.voice

import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.message.*
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.voice.*
import com.trektalk.shared.storage.VoiceMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceTest : PhonesTest() {
    private suspend fun Phone.missed(): List<MissedTalk> =
        database.voiceDao().observeMissed(squads.roomIds.single()).first()

    /** Everyone records a trek with the squad, because live talk needs one. */
    private suspend fun TestScope.trekWith(server: FakeServer, vararg names: String): List<Phone> =
        squadOf(server, *names).onEach { it.trekTogether() }

    /** Without the chat's own messages, such as that a trek has started. */
    private fun FakeServer.talks() = stored.count { checkNotNull(it.third.message)[1] == MessageType.VoiceClip.code }

    private fun TestScope.talk(phone: Phone, millis: Long) {
        phone.voice.startTalking()
        advanceTimeBy(millis)
        phone.voice.stopTalking()
        advanceTimeBy(30)
    }

    @Test
    fun `a talk is heard live, sent, and not listed as missed`() = runTest {
        val server = server()
        val (asha, ravi) = trekWith(server, "Ravi")
        val begin = currentTime
        asha.voice.startTalking()
        advanceTimeBy(1_500)
        assertEquals(14, asha.voice.secondsLeft.value)
        assertTrue("playing after ${currentTime - begin} ms", ravi.loudspeaker.heard.isNotEmpty())
        assertEquals(Speaker("Asha"), ravi.voice.speaker.value)
        assertTrue(ravi.voice.busy.value)
        ravi.voice.startTalking()
        runCurrent()
        assertNull("the channel is busy", ravi.voice.secondsLeft.value)
        advanceTimeBy(2_500)
        asha.voice.stopTalking()
        advanceTimeBy(3_000)
        assertEquals(TalkStatus.Sent, asha.voice.status.value)
        assertEquals(asha.microphone.spoken, ravi.loudspeaker.heard)
        assertEquals(1, ravi.loudspeaker.finished)
        assertFalse(ravi.voice.busy.value)
        assertNull(ravi.voice.speaker.value)
        assertTrue(ravi.missed().isEmpty())
        // The stored copy arrives again after a restart.
        ravi.restart()
        advanceTimeBy(5_000)
        assertTrue(ravi.missed().isEmpty())
        assertEquals(1, server.talks())
    }

    @Test
    fun `a talk stops by itself after 15 seconds and an accidental touch sends nothing`() = runTest {
        val server = server()
        val (asha, ravi) = trekWith(server, "Ravi")
        talk(asha, 400)
        advanceTimeBy(5_000)
        assertTrue(server.talks() == 0 && ravi.loudspeaker.heard.isEmpty())
        assertNull(asha.voice.status.value)
        asha.microphone.spoken.clear()
        asha.voice.startTalking()
        advanceTimeBy(15_100)
        assertNull(asha.voice.secondsLeft.value)
        advanceTimeBy(5_000)
        assertEquals(750, asha.microphone.spoken.size)
        assertEquals(asha.microphone.spoken, ravi.loudspeaker.heard)
    }

    @Test
    fun `talks made without signal wait, and are listed exactly once for someone who was away`() = runTest {
        val server = server()
        val (asha, ravi) = trekWith(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        repeat(2) { talk(asha, 2_000) }
        server.loseSignal()
        talk(asha, 3_000)
        assertEquals(TalkStatus.Waiting, asha.voice.status.value)
        asha.restart()
        assertEquals("also after a restart", TalkStatus.Waiting, asha.voice.status.value)
        advanceTimeBy(300_000)
        server.signal = true
        advanceTimeBy(17_000)
        assertEquals(TalkStatus.Sent, asha.voice.status.value)
        repeat(3) {
            ravi.active.value = true
            advanceTimeBy(5_000)
            assertEquals(listOf(3, 2, 2), ravi.missed().map { (it.lengthMillis + 500) / 1000 })
            ravi.active.value = false
            runCurrent()
        }
        assertTrue(ravi.missed().all { it.name == "Asha" && it.state == RecordingState.New })
        assertTrue("nothing plays by itself", ravi.loudspeaker.heard.isEmpty())
    }

    @Test
    fun `a talk without signal for 30 minutes is not sent`() = runTest {
        for (appStaysOpen in listOf(true, false)) {
            val server = server()
            val (asha, ravi) = trekWith(server, "Ravi$appStaysOpen")
            server.loseSignal()
            talk(asha, 2_000)
            asha.active.value = appStaysOpen
            advanceTimeBy(31 * 60_000)
            if (!appStaysOpen) asha.restart()
            server.signal = true
            asha.active.value = true
            advanceTimeBy(17_000)
            assertEquals(LinkState.Connected, asha.link())
            assertEquals(TalkStatus.NotSent, asha.voice.status.value)
            assertEquals(0, server.talks())
            ravi.leave()
            asha.leave()
            runCurrent()
        }
    }

    @Test
    fun `signal that drops in the middle leaves a missed talk with everything`() = runTest {
        val server = server()
        val (asha, ravi) = trekWith(server, "Ravi")
        asha.voice.startTalking()
        advanceTimeBy(3_000)
        server.loseSignal()
        advanceTimeBy(2_000)
        asha.voice.stopTalking()
        advanceTimeBy(4_000)
        assertFalse("free again after the silence", ravi.voice.busy.value)
        assertTrue(ravi.loudspeaker.heard.size in 100..150)
        server.signal = true
        advanceTimeBy(40_000)
        val missed = ravi.missed().single()
        assertEquals(asha.microphone.spoken.size * 20, missed.lengthMillis)

        ravi.loudspeaker.heard.clear()
        ravi.voice.playOrStop(missed)
        runCurrent()
        assertEquals(TalkId(missed.senderId, missed.talkId), ravi.voice.playing.value)
        advanceTimeBy(6_000)
        assertEquals(asha.microphone.spoken, ravi.loudspeaker.heard)
        assertNull(ravi.voice.playing.value)
        assertEquals(RecordingState.Played, ravi.missed().single().state)
    }

    @Test
    fun `during a phone call nothing plays and the talk is listed`() = runTest {
        val (asha, ravi) = trekWith(server(), "Ravi")
        ravi.loudspeaker.isInCall = true
        talk(asha, 4_000)
        advanceTimeBy(5_000)
        assertTrue(ravi.loudspeaker.heard.isEmpty())
        assertFalse(ravi.voice.busy.value)
        val missed = ravi.missed().single()
        ravi.voice.playOrStop(missed)
        advanceTimeBy(1_000)
        assertEquals("still new, because it could not be played", RecordingState.New, ravi.missed().single().state)
    }

    @Test
    fun `two people at once are heard one after the other`() = runTest {
        val (asha, ravi, meera) = trekWith(server(), "Ravi", "Meera")
        asha.voice.startTalking()
        ravi.voice.startTalking()
        advanceTimeBy(3_000)
        asha.voice.stopTalking()
        ravi.voice.stopTalking()
        advanceTimeBy(8_000)
        val heard = meera.loudspeaker.heard
        assertEquals(asha.microphone.spoken.size + ravi.microphone.spoken.size, heard.size)
        val first = heard.take(heard.size / 2)
        assertTrue(first == asha.microphone.spoken || first == ravi.microphone.spoken)
        assertTrue(meera.missed().isEmpty())
        assertEquals(asha.microphone.spoken, ravi.loudspeaker.heard)
    }

    @Test
    fun `playing a missed talk can be stopped, and a live one stops it`() = runTest {
        val server = server()
        val (asha, ravi) = trekWith(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        talk(asha, 6_000)
        ravi.active.value = true
        advanceTimeBy(3_000)
        val missed = ravi.missed().single()
        ravi.voice.playOrStop(missed)
        advanceTimeBy(1_000)
        ravi.voice.playOrStop(missed)
        advanceTimeBy(1_000)
        assertNull(ravi.voice.playing.value)
        assertTrue(ravi.loudspeaker.heard.size < 100)

        ravi.loudspeaker.heard.clear()
        val old = asha.microphone.spoken.toList()
        asha.microphone.spoken.clear()
        ravi.voice.playOrStop(missed)
        advanceTimeBy(500)
        talk(asha, 2_000)
        advanceTimeBy(10_000)
        val heard = ravi.loudspeaker.heard
        assertEquals("the live talk is whole", asha.microphone.spoken, heard.takeLast(asha.microphone.spoken.size))
        val before = heard.dropLast(asha.microphone.spoken.size)
        assertTrue("${before.size}", before.size < old.size && before == old.take(before.size))
        assertNull(ravi.voice.playing.value)
        assertEquals(1, ravi.missed().size)
    }

    @Test
    fun `microphone problems are shown and what was said is kept`() = runTest {
        val server = server()
        val (asha, _) = trekWith(server, "Ravi")
        asha.microphone.isBroken = true
        talk(asha, 2_000)
        assertTrue(asha.voice.microphoneFailed.value)
        assertEquals(0, server.talks())
        asha.voice.microphoneFailureSeen()
        asha.microphone.isBroken = false
        asha.microphone.failAfter = 100
        talk(asha, 5_000)
        advanceTimeBy(1_000)
        assertTrue(asha.voice.microphoneFailed.value)
        assertEquals(TalkStatus.Sent, asha.voice.status.value)
    }

    @Test
    fun `talks are kept for 15 days, and deleted when leaving`() = runTest {
        val server = server()
        val (asha, ravi) = trekWith(server, "Ravi")
        val room = asha.invite().roomId
        ravi.active.value = false
        runCurrent()
        talk(asha, 2_000)
        ravi.active.value = true
        advanceTimeBy(3_000)
        val talk = ravi.missed().single()

        // Simulating every second of 15 days would take minutes, so the talk is made older instead.
        fun listWithAge(seconds: Long) = ravi.database.voiceDao().replace(
            VoiceMessage(
                room, talk.senderId, talk.talkId, talk.name, ravi.now() - seconds, talk.lengthMillis,
                asha.microphone.spoken.toBytes(), RecordingState.New,
            ),
        )
        val limit = 15 * 24 * 60 * 60L
        listWithAge(limit - 120)
        advanceTimeBy(61_000)
        assertEquals(1, ravi.missed().size)
        advanceTimeBy(121_000)
        assertTrue(ravi.missed().isEmpty())
        val clip = Content.VoiceClip(talk.talkId, asha.microphone.spoken)

        // A copy that arrives too late is not listed again.
        fun arrive(age: Long) = ravi.voice.received(
            room,
            ReceivedMessage(MessageId(talk.senderId, 1, 1), ravi.now() - age, clip),
            live = false,
        )
        arrive(limit + 1)
        assertTrue(ravi.missed().isEmpty())
        arrive(limit - 120)
        assertEquals(1, ravi.missed().size)
        ravi.leave()
        runCurrent()
        assertTrue(ravi.database.voiceDao().observeMissed(room).first().isEmpty())
    }

    @Test
    fun `with full storage a talk counts as not sent, and the microphone gets no blame`() = runTest {
        val (asha, ravi) = trekWith(server(), "Ravi")
        asha.fillStorage("INSERT ON outbox")
        ravi.fillStorage("INSERT ON voice_messages")
        talk(asha, 2_000)
        advanceTimeBy(5_000)
        assertEquals(TalkStatus.NotSent, asha.voice.status.value)
        assertFalse(asha.voice.microphoneFailed.value)
        assertEquals(asha.microphone.spoken, ravi.loudspeaker.heard)
        assertFalse(ravi.voice.busy.value)
    }

    @Test
    fun `after the loudspeaker failed, the next talk begins with a new one`() = runTest {
        val (asha, ravi, meera) = trekWith(server(), "Ravi", "Meera")
        meera.loudspeaker.isBroken = true
        asha.voice.startTalking()
        ravi.voice.startTalking()
        advanceTimeBy(2_000)
        asha.voice.stopTalking()
        ravi.voice.stopTalking()
        advanceTimeBy(5_000)
        assertTrue(meera.loudspeaker.heard.isNotEmpty())
    }
}
