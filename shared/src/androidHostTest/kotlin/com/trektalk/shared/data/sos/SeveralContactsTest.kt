package com.trektalk.shared.data.sos

import com.trektalk.shared.data.phone.FakeTextSender
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.domain.sos.TextTicket
import com.trektalk.shared.domain.sos.cleaned
import com.trektalk.shared.domain.sos.isSameNumber
import com.trektalk.shared.domain.sos.moved
import com.trektalk.shared.domain.sos.saved
import com.trektalk.shared.domain.sos.withFirst
import com.trektalk.shared.storage.OwnSosEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val ONE = SosContact("111", "Mum")
private val TWO = SosContact("222")
private val THREE = SosContact("333", "Ravi")
private val FIVE = listOf(ONE, TWO, THREE, SosContact("444"), SosContact("555"))

/** The phone company is a stand-in. No test sends a real text. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeveralContactsTest : PhonesTest() {
    private val Phone.given get() = textSender.given
    private fun Phone.sent() = given.map { it.number to it.ticket.kind }
    private fun help(vararg contacts: SosContact) = contacts.map { it.number to TextKind.Help }
    private fun safe(vararg contacts: SosContact) = contacts.map { it.number to TextKind.Safe }

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private suspend fun Phone.statuses() =
        texts.statuses(checkNotNull(sos.own.value).sosId).first().map { it.status }

    private suspend fun Phone.result(outcome: TextOutcome, given: FakeTextSender.Given, parts: Int = 1) =
        texts.report(given.ticket, parts, outcome)

    /** Every text that has no result yet gets this one. */
    private suspend fun Phone.answer(outcome: TextOutcome, from: Int = 0): Int {
        for (text in given.drop(from)) result(outcome, text)
        return given.size
    }

    private fun Phone.change(contacts: List<SosContact>) {
        store.emergencyContacts = contacts
        texts.contactChanged()
    }

    private fun TestScope.phone(vararg contacts: SosContact): Phone = Phone(this, server(), "Asha").also {
        it.store.emergencyContacts = contacts.toList()
        it.textSender.readiness = TextReadiness.Ready
        it.point = it.at(30.5)
        it.restart()
    }

    private fun TestScope.startedPhone(vararg contacts: SosContact): Phone = phone(*contacts).also {
        it.sos.start()
        runCurrent()
    }

    @Test
    fun `no number twice, five at most, and the order can be changed`() {
        var list = listOf(ONE)
        list = list.saved(SosContact("1 1-1", "again"))
        assertEquals(listOf(ONE), list)
        for (contact in FIVE + SosContact("666")) list = list.saved(contact)
        assertEquals(FIVE, list)
        assertEquals("a number of somebody else", FIVE, list.saved(SosContact("222"), 0))
        assertEquals("999", list.saved(SosContact("999"), 0)[0].number)
        assertEquals(listOf(TWO, ONE), listOf(ONE, TWO).moved(1, -1))
        assertEquals(listOf(ONE, TWO), listOf(ONE, TWO).moved(0, -1))
        assertEquals(listOf(SosContact("999"), TWO), listOf(ONE, TWO).withFirst("999"))
        assertEquals(listOf(ONE, TWO), listOf(ONE, TWO).withFirst("111"))
        assertEquals(listOf(SosContact("222")), listOf(ONE, TWO).withFirst("222"))
        assertEquals(listOf(TWO), listOf(ONE, TWO).withFirst(""))
    }

    @Test
    fun `the same number is known with and without its country`() {
        val same = listOf("+91 98765 43210", "0091 98765-43210", "098765 43210", "9876543210")
        for (one in same) for (other in same) assertTrue("$one, $other", isSameNumber(one, other))
        for (other in listOf("+91 98765 43211", "+1 98765 43210", "43210", "3210", "112", "+9111 9876543210")) {
            assertEquals(other, false, isSameNumber("+91 98765 43210", other))
            assertEquals(other, false, isSameNumber(other, "+91 98765 43210"))
        }
        assertEquals("short ones only as a whole", false, isSameNumber("+91112", "112"))
        val list = same.map { SosContact(it) }
        assertEquals(list.take(1), list.cleaned())
        assertEquals(list.take(1), list.take(1).saved(list[2]))
    }

    @Test
    fun `a number that is only written in another way during an SOS is no second text`() = runTest {
        val asha = startedPhone(SosContact("98765 43210", "Mum"))
        asha.result(TextOutcome.Sent, asha.given[0])
        asha.change(listOf(SosContact("+91 98765 43210", "Mum")))
        seconds(3600)
        assertEquals(1, asha.given.size)
        assertTrue(asha.statuses().single() is TextStatus.Sent)
        asha.sos.end()
        runCurrent()
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.given.map { it.ticket.kind })
    }

    @Test
    fun `a number that did not work gets the text at once when it is written with its country`() = runTest {
        val asha = startedPhone(SosContact("98765 43210"))
        asha.result(TextOutcome.Never, asha.given[0])
        asha.change(listOf(SosContact("+91 98765 43210")))
        runCurrent()
        assertEquals(listOf("9876543210", "+919876543210"), asha.given.map { it.number })
        assertEquals(TextStatus.Sending(), asha.statuses().single())
    }

    @Test
    fun `the first texts of a new SOS go out although many were tried before`() = runTest {
        val asha = phone(ONE, TWO, THREE)
        asha.settings.setText("sosTextsGiven", List(MOST_TEXTS) { asha.now() }.joinToString(","))
        asha.sos.start()
        runCurrent()
        assertEquals(help(ONE, TWO, THREE), asha.sent())
        asha.answer(TextOutcome.NoSignal)
        seconds(600)
        assertEquals("but no try is repeated", 3, asha.given.size)
    }

    @Test
    fun `the number saved before is the first contact, and stays until the list is saved`() = runTest {
        val asha = phone()
        asha.settings.setText("emergencyContacts", null)
        asha.settings.setText("emergencyNumber", "111")
        assertEquals(listOf(SosContact("111")), asha.store.emergencyContacts)
        asha.settings.setText("emergencyContacts", "broken")
        assertEquals(listOf(SosContact("111")), asha.store.emergencyContacts)
        asha.store.emergencyContacts = asha.store.emergencyContacts.saved(TWO)
        assertEquals(listOf(SosContact("111"), TWO), asha.store.emergencyContacts)
        assertNull(asha.settings.text("emergencyNumber"))
        asha.store.emergencyContacts = emptyList()
        assertEquals("removed for good", emptyList<SosContact>(), asha.store.emergencyContacts)
    }

    /** A record as the version with one contact saved it, of an SOS that goes on during the update. */
    private suspend fun TestScope.updated(help: String, number: String = "111"): Phone {
        val asha = phone(ONE)
        asha.database.sosDao().addOwn(OwnSosEntity(7, asha.now()))
        asha.settings.setText("emergencyContacts", null)
        asha.settings.setText("emergencyNumber", "111")
        asha.settings.setText(
            "sosTexts",
            """{"sosId":7,"number":"$number","steps":{"Help":{"state":"$help","at":${asha.now()},"attempt":1}}}""",
        )
        // Without a position, so that no text with one follows.
        asha.point = null
        asha.restart()
        return asha
    }

    @Test
    fun `an SOS that runs during the update goes on without a second text`() = runTest {
        val asha = updated("handed")
        seconds(3600)
        assertTrue(asha.given.isEmpty())
        // The result of the old version's text comes late, with its old ticket.
        asha.texts.report(TextTicket(7, TextKind.Help, 1), 1, TextOutcome.Sent)
        runCurrent()
        assertTrue(asha.statuses().single() is TextStatus.Sent)
        asha.sos.end()
        runCurrent()
        assertEquals(safe(ONE), asha.sent())
    }

    @Test
    fun `an old try that waits is repeated for the same person, and a new contact cannot get its result`() = runTest {
        val asha = updated("waiting")
        seconds(100)
        assertEquals(help(ONE), asha.sent())
        assertEquals(2, asha.given.single().ticket.attempt)
        asha.change(listOf(TWO, SosContact("111")))
        runCurrent()
        assertEquals(help(ONE, TWO), asha.sent())
        asha.texts.report(TextTicket(7, TextKind.Help, 1), 1, TextOutcome.Sent)
        runCurrent()
        assertTrue(asha.statuses().none { it is TextStatus.Sent })
    }

    @Test
    fun `an old SOS that was to be texted by hand stays that way, also for a new contact`() = runTest {
        val asha = updated("byHand", number = "")
        asha.change(listOf(ONE, TWO))
        seconds(3600)
        assertTrue(asha.given.isEmpty())
        assertEquals(listOf(TextStatus.ByHand, TextStatus.ByHand), asha.statuses())
    }

    @Test
    fun `all get it one after the other, and a number that fails or stays silent holds up nobody`() = runTest {
        val asha = startedPhone(ONE, TWO, THREE)
        assertEquals(help(ONE, TWO, THREE), asha.sent())
        asha.result(TextOutcome.Never, asha.given[1])
        asha.result(TextOutcome.Sent, asha.given[2])
        runCurrent()
        val (first, second, third) = asha.statuses()
        assertEquals(TextStatus.Sending(), first)
        assertEquals(TextStatus.Failed, second)
        assertTrue(third is TextStatus.Sent)
        asha.sos.end()
        runCurrent()
        assertEquals("safe does not wait for the silent one", safe(THREE), asha.sent().drop(3))
        seconds(NO_RESULT_SECONDS)
        assertEquals("and only who got it hears it", 4, asha.given.size)
        asha.result(TextOutcome.Sent, asha.given[0])
        runCurrent()
        assertEquals(safe(THREE, ONE), asha.sent().drop(3))
    }

    @Test
    fun `without signal five contacts stay below the limit, also across restarts, and all get it later`() = runTest {
        val asha = startedPhone(*FIVE.toTypedArray())
        val times = mutableListOf<Long>()
        var answered = 0
        val start = asha.now()
        while (asha.now() < start + 3 * 3600) {
            repeat(asha.given.size - times.size) { times += asha.now() }
            answered = asha.answer(TextOutcome.NoSignal, answered)
            if (asha.now() % 600 < 5) asha.restart()
            seconds(5)
        }
        for (time in times) assertTrue(times.count { it in time - TEXTS_SECONDS + 5..time } <= MOST_TEXTS - FIVE.size)
        assertEquals("each gets a turn", FIVE.size, asha.given.takeLast(10).map { it.number }.distinct().size)
        // Some of the last tries may still be without a result, and count if it comes.
        val before = answered
        val back = asha.now()
        val sentTo = mutableSetOf<String>()
        while (asha.now() < back + TEXTS_SECONDS) {
            for (text in asha.given.drop(answered)) sentTo += text.number
            answered = asha.answer(TextOutcome.Sent, answered)
            seconds(1)
        }
        assertEquals(FIVE.size, sentTo.size)
        assertEquals("one for each, and no more", before + FIVE.size, asha.given.size)
    }

    @Test
    fun `once one text goes out, the others follow at once`() = runTest {
        val asha = startedPhone(ONE, TWO, THREE)
        var answered = 0
        repeat(120) {
            answered = asha.answer(TextOutcome.NoSignal, answered)
            seconds(5)
        }
        seconds(1)
        while (asha.given.size == answered) seconds(1)
        val start = asha.now()
        asha.result(TextOutcome.Sent, asha.given.last())
        seconds(1)
        answered = asha.given.size
        assertTrue(asha.now() - start <= 1)
        assertEquals(TextKind.Help, asha.given.last().ticket.kind)
    }

    @Test
    fun `long texts count by their parts`() = runTest {
        val asha = phone(*FIVE.toTypedArray())
        asha.textSender.parts = 6
        asha.sos.start()
        runCurrent()
        assertEquals("a fifth would be 30 parts", help(*FIVE.take(4).toTypedArray()), asha.sent())
        assertEquals(TextStatus.Trying, asha.statuses().last())
        seconds(TEXTS_SECONDS + 1)
        assertEquals("555", asha.given.last().number)
    }

    @Test
    fun `a clock that was set back holds texts up for half an hour at most`() = runTest {
        val asha = phone(ONE)
        val later = asha.now() + 30 * 24 * 3600
        asha.settings.setText("sosTextsGiven", List(MOST_FIRST_TEXTS) { later }.joinToString(","))
        asha.sos.start()
        runCurrent()
        assertTrue(asha.given.isEmpty())
        assertEquals(listOf(TextStatus.Trying), asha.statuses())
        asha.restart()
        seconds(TEXTS_SECONDS + 1)
        assertEquals(help(ONE), asha.sent())
    }

    @Test
    fun `a clock that is set back during an SOS does not end the pauses between tries`() = runTest {
        val asha = startedPhone(ONE, TWO)
        asha.result(TextOutcome.Sent, asha.given[0])
        asha.clockError = -3600
        asha.result(TextOutcome.Refused, asha.given[1])
        seconds(10)
        assertEquals("not at once", 2, asha.given.size)
        seconds(21)
        assertEquals(help(ONE, TWO, TWO), asha.sent())
    }

    @Test
    fun `I am safe is not starved by the tries before it`() = runTest {
        val asha = startedPhone(*FIVE.toTypedArray())
        asha.result(TextOutcome.Sent, asha.given[0])
        var answered = 1
        repeat(360) {
            answered = asha.answer(TextOutcome.NoSignal, answered)
            seconds(5)
        }
        asha.sos.end()
        runCurrent()
        assertEquals(safe(ONE), asha.sent().takeLast(1))
    }

    @Test
    fun `an app that is closed at every step never texts anybody twice`() = runTest {
        val asha = phone(ONE, TWO, THREE)
        asha.point = null
        asha.sos.start()
        runCurrent()
        val first = asha.given.toList()
        asha.restart()
        seconds(1)
        for (text in first) {
            asha.result(TextOutcome.Sent, text)
            asha.restart()
            runCurrent()
        }
        asha.point = asha.at(30.6)
        seconds(10)
        for (text in asha.given.drop(3)) {
            asha.restart()
            asha.result(TextOutcome.Sent, text)
        }
        seconds(3600)
        asha.sos.end()
        runCurrent()
        asha.restart()
        seconds(3600)
        asha.answer(TextOutcome.Sent)
        asha.restart()
        seconds(13 * 3600)
        assertEquals(asha.sent().distinct(), asha.sent())
        assertEquals(9, asha.sent().size)
    }

    @Test
    fun `adding, moving, changing and removing a contact during an SOS leaves the others alone`() = runTest {
        val asha = startedPhone(ONE, TWO)
        asha.result(TextOutcome.Sent, asha.given[0])
        asha.result(TextOutcome.NoSignal, asha.given[1])
        asha.change(listOf(THREE, TWO, ONE))
        runCurrent()
        assertEquals(help(ONE, TWO, THREE), asha.sent())
        asha.result(TextOutcome.Sent, asha.given[2])
        // Two is removed before it ever got the text, and one after it did.
        asha.change(listOf(THREE))
        seconds(3600)
        assertEquals(3, asha.given.size)
        asha.change(listOf(THREE, ONE))
        seconds(60)
        assertEquals("added again is no second text", 3, asha.given.size)
        asha.change(listOf(THREE))
        asha.sos.end()
        runCurrent()
        assertEquals(safe(THREE, ONE), asha.sent().drop(3))
    }

    @Test
    fun `without permission nobody is texted, and the list says by hand`() = runTest {
        val asha = phone(ONE, TWO)
        asha.textSender.readiness = TextReadiness.NotAllowed
        asha.sos.start()
        runCurrent()
        assertEquals(listOf(TextStatus.ByHand, TextStatus.ByHand), asha.statuses())
        assertTrue(asha.given.isEmpty())
    }

    @Test
    fun `the help text has the same words for everybody`() = runTest {
        val asha = startedPhone(ONE, TWO)
        assertTrue(asha.given.all { it.text is EmergencyText.Help })
    }
}
