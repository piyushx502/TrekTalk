package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.sos.OwnSos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionRuleTest {
    @Test
    fun `the phone stays connected while it is needed, and a short look away does not matter`() = runTest {
        val isVisible = MutableStateFlow(true)
        val isRecording = MutableStateFlow(false)
        val ownSos = MutableStateFlow<OwnSos?>(null)
        var isConnected: Boolean? = null
        backgroundScope.launch {
            shouldConnect(isVisible, isRecording, ownSos).collect { isConnected = it }
        }
        fun check(expected: Boolean, change: () -> Unit) {
            change()
            runCurrent()
            assertEquals(expected, isConnected)
        }

        check(true) {}
        check(true) { isVisible.value = false }
        check(true) { advanceTimeBy(4_900) }
        check(true) { isVisible.value = true }
        check(true) { advanceTimeBy(60_000) }
        check(true) { isVisible.value = false }
        check(false) { advanceTimeBy(5_100) }
        check(true) { isRecording.value = true }
        check(false) { isRecording.value = false }
        check(true) { ownSos.value = OwnSos(1, 1) }
        check(false) { ownSos.value = null }
        check(true) { isVisible.value = true }
    }

    @Test
    fun `an app that Android has started unseen connects at once`() = runTest {
        var isConnected: Boolean? = null
        backgroundScope.launch {
            shouldConnect(flowOf(false), flowOf(true), flowOf(null)).collect { isConnected = it }
        }
        runCurrent()
        assertEquals(true, isConnected)
    }

    @Test
    fun `a message about an SOS keeps the connection until it is sent, but not forever`() = runTest {
        val newestUrgent = MutableStateFlow<Long?>(1)
        var isConnected: Boolean? = null
        backgroundScope.launch {
            shouldConnect(flowOf(false), flowOf(false), flowOf(null), newestUrgent).collect { isConnected = it }
        }
        fun check(expected: Boolean, change: () -> Unit) {
            change()
            runCurrent()
            assertEquals(expected, isConnected)
        }

        check(true) {}
        check(false) { newestUrgent.value = null }
        check(true) { newestUrgent.value = 2 }
        check(true) { advanceTimeBy(14 * 60_000) }
        check(false) { advanceTimeBy(61_000) }
        check(true) { newestUrgent.value = 3 }
    }
}
