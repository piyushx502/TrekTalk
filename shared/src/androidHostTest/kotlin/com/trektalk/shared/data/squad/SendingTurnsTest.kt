package com.trektalk.shared.data.squad

import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SendingTurnsTest {
    private fun TestScope.turns() = SendingTurns { currentTime / 1000 }

    @Test
    fun `after a tap, a photo waits until the voice message was looked for, however long that takes`() = runTest {
        val turns = turns()
        turns.refused(Lane.Voice)
        turns.refused(Lane.Photo)
        val photo = backgroundScope.launch { turns.untilDue(Lane.Photo) }
        runCurrent()
        turns.tryNow()
        runCurrent()
        assertFalse(photo.isCompleted)
        turns.looked(Lane.Voice, isFound = true)
        runCurrent()
        assertFalse(photo.isCompleted)
        turns.looked(Lane.Voice, isFound = false)
        runCurrent()
        assertTrue(photo.isCompleted)
    }

    @Test
    fun `a photo does not wait for a voice message that is gone or that was never refused`() = runTest {
        val turns = turns()
        turns.tryNow()
        turns.untilDue(Lane.Photo)
        turns.refused(Lane.Voice)
        turns.looked(Lane.Voice, isFound = false)
        turns.tryNow()
        turns.untilDue(Lane.Photo)
    }
}
