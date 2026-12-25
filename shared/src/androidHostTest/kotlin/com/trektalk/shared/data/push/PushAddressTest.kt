package com.trektalk.shared.data.push

import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.push.TestAlarm
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When this phone has an address for notifications, and that Google is not contacted otherwise. */
@OptIn(ExperimentalCoroutinesApi::class)
class PushAddressTest : PhonesTest() {
    private inner class Post(private val test: TestScope, val phone: Phone) {
        val google = FakePushPhone()
        val visible = MutableStateFlow(false)
        private var scope = newScope()
        var address = create()

        private fun newScope() = test.backgroundScope.coroutineContext.let { CoroutineScope(it + Job(it.job)) }
        private fun create() = PushAddress(
            phone.server, google, phone.squads, phone.settings, visible, scope, EmptyCoroutineContext, phone.now,
        ).also { test.runCurrent() }

        fun restart() {
            scope.cancel()
            visible.value = false
            scope = newScope()
            phone.restart()
            address = create()
        }

        fun state() = address.state.value
        fun open() {
            visible.value = true
            test.runCurrent()
        }
    }

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    @Test
    fun `Google is contacted only in a squad, after the explanation, and with the permission`() = runTest {
        val server = server()
        val phone = Phone(this, server, "Asha")
        val post = Post(this, phone).also { it.open() }
        assertEquals(PushState.NoSquad, post.state())
        phone.create()
        runCurrent()
        assertEquals(PushState.NotAsked, post.state())
        post.google.allowed = false
        post.address.agree()
        runCurrent()
        assertEquals(PushState.Refused, post.state())
        assertEquals(0, post.google.contacts)
        assertEquals(0, server.addressesSet)

        post.google.allowed = true
        post.address.look()
        runCurrent()
        assertEquals(PushState.Ready, post.state())
        assertEquals("address 1" to emptyList<String>(), server.addresses["user-Asha"])

        post.google.sosOn = false
        post.address.look()
        runCurrent()
        assertEquals(PushState.SosOff, post.state())
        assertEquals("nothing has changed for the server", 1, server.addressesSet)
    }

    @Test
    fun `it is renewed when the app is opened, each week, and when mute, squads or the user change`() = runTest(
        timeout = 5.minutes, // A week of simulated time takes longer than the usual minute on a slow PC.
    ) {
        val server = server()
        val asha = creator(server)
        val post = Post(this, asha).also { it.open() }
        post.address.agree()
        runCurrent()
        assertEquals(1, server.addressesSet)
        post.restart()
        assertEquals("a signal that wakes the app has no time for it", 1, server.addressesSet)
        post.open()
        assertEquals(2, server.addressesSet)
        seconds(RENEW_SECONDS + 1)
        assertEquals(3, server.addressesSet)

        val room = asha.squads.roomIds.single()
        asha.squads.setMuted(room, true)
        runCurrent()
        assertEquals(listOf(room), server.addresses["user-Asha"]?.second)
        asha.create("Family")
        runCurrent()
        assertEquals("the server must know the new squad", 5, server.addressesSet)
        asha.server.newUsers.value++
        runCurrent()
        assertEquals("the address moves along", 6, server.addressesSet)
        post.google.address = "address 2"
        post.address.changed("address 2")
        runCurrent()
        assertEquals("address 2", server.addresses["user-Asha"]?.first)
    }

    @Test
    fun `it is taken back with the last squad or the permission`() = runTest {
        val server = server()
        val asha = creator(server)
        val post = Post(this, asha).also { it.open() }
        post.address.agree()
        runCurrent()
        assertTrue(post.google.isRegistered)
        post.google.allowed = false
        post.address.look()
        runCurrent()
        assertEquals(emptySet<String>(), server.addresses.keys)
        assertFalse(post.google.isRegistered)
        assertEquals(PushState.Refused, post.state())

        post.google.allowed = true
        post.address.look()
        runCurrent()
        assertEquals(setOf("user-Asha"), server.addresses.keys)
        asha.leave()
        seconds(2)
        assertEquals(PushState.NoSquad, post.state())
        assertFalse(post.google.isRegistered)
        assertEquals(emptySet<String>(), server.addresses.keys)
        val contacts = post.google.contacts
        post.address.look()
        runCurrent()
        assertEquals("nothing is left to take back", contacts, post.google.contacts)
        asha.create("New")
        runCurrent()
        assertEquals(setOf("user-Asha"), server.addresses.keys)
    }

    @Test
    fun `it tries again without signal, and says so when the server or Google is missing`() = runTest {
        val server = server()
        val asha = creator(server)
        val post = Post(this, asha).also { it.open() }
        post.google.hasSignal = false
        post.address.agree()
        runCurrent()
        assertEquals(PushState.Waiting, post.state())
        post.google.hasSignal = true
        seconds(31)
        assertEquals(PushState.Ready, post.state())

        server.knowsPush = false
        assertEquals(TestResult.Failed, post.address.sendTestAlarm())
        assertEquals(PushState.ServerMissing, post.state())
        post.google.service = PushService.NoGoogle
        post.address.look()
        runCurrent()
        assertEquals(PushState.NoGoogle, post.state())
        post.google.service = PushService.NotSetUp
        post.address.look()
        runCurrent()
        assertEquals(PushState.NotSetUp, post.state())
    }

    @Test
    fun `a lost address is set again, and tests are limited`() = runTest {
        val server = server()
        val asha = creator(server)
        val post = Post(this, asha).also { it.open() }
        post.address.agree()
        runCurrent()
        server.addresses.clear()
        assertEquals(TestResult.NoAddress, post.address.sendTestAlarm())
        runCurrent()
        assertEquals(setOf("user-Asha"), server.addresses.keys)
        repeat(5) { assertEquals(TestResult.Sent, post.address.sendTestAlarm()) }
        assertEquals(TestResult.TooMany, post.address.sendTestAlarm())
        asha.server.goOffline()
        assertEquals(TestResult.NoConnection, post.address.sendTestAlarm())
    }

    @Test
    fun `it is explained once, never during an SOS, and again when asked for`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val (asha, ravi) = squadOf(server(), "Ravi")
            val post = Post(this, ravi).also { it.open() }
            val model = PushViewModel(post.address, ravi.sos)
            backgroundScope.launch { model.state.collect { } }
            runCurrent()
            assertTrue(model.state.value.isQuestionDue)
            asha.sos.start()
            seconds(2)
            assertFalse(model.state.value.isQuestionDue)
            ravi.sos.seen(ravi.sos.alerts.value.single())
            seconds(1)
            assertTrue(model.state.value.isQuestionDue)
            ravi.sos.start()
            seconds(1)
            assertFalse(model.state.value.isQuestionDue)
            assertFalse(model.mayAskAndroid)
            ravi.sos.end()
            seconds(1)
            model.putOff()
            runCurrent()
            assertFalse(model.state.value.isQuestionDue)
            assertEquals(0, post.google.contacts)

            model.ask()
            runCurrent()
            assertTrue(model.state.value.isQuestionDue)
            model.agreed()
            runCurrent()
            assertEquals(PushState.Ready, model.state.value.push)
            model.sendTestAlarm()
            runCurrent()
            assertEquals(TestAlarm.Sent, model.state.value.test)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
