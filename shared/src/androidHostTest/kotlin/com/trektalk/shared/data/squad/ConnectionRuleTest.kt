package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.sos.OwnSos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
}
