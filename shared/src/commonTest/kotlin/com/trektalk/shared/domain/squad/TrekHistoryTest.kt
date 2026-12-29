package com.trektalk.shared.domain.squad

import com.trektalk.shared.domain.message.MessageId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val RAVI = 1L
private const val MEERA = 2L
private const val DEV = 3L
private const val MINUTE = 60L
private const val HOUR = 60 * MINUTE

/** Only the rules, with the words in any order. The times are small numbers. */
class TrekHistoryTest {
    private var count = 0
    private val start = 100 * HOUR

    private fun word(
        who: Long, kind: TrekWordKind, time: Long, trek: Pair<Long, Long> = 0L to 0L, since: Long = 0,
        asked: Set<Long> = emptySet(),
    ) = TrekWord(MessageId(who, 1, count++), kind, time, trek.first, trek.second, since, asked)

    private fun read(
        words: List<TrekWord>, now: Long, me: Long = DEV, present: Set<Long> = setOf(RAVI, MEERA, DEV),
        heard: Map<Long, Long> = emptyMap(),
    ): SquadTrek? {
        val expected = TrekHistory(words, me, present, now, heard).running
        repeat(20) {
            assertEquals(expected, TrekHistory(words.shuffled(Random(it)), me, present, now, heard).running)
        }
        return expected
    }

    private fun SquadTrek?.status() = checkNotNull(this).people.associate { it.senderId to it.status }

    @Test
    fun `everybody is shown with what they said`() {
        val words = listOf(
            word(RAVI, TrekWordKind.Started, start, asked = setOf(MEERA)),
            word(MEERA, TrekWordKind.NotComing, start + MINUTE, RAVI to start),
        )
        val before = read(words.take(1), start + 1)
        assertEquals(
            mapOf(RAVI to TrekStatus.OnTrek, MEERA to TrekStatus.NoAnswer, DEV to TrekStatus.NotAsked),
            before.status(),
        )
        assertEquals(RAVI, before?.starterId)
        assertEquals(listOf(false), before?.questions?.map { it.isForMe })
        assertEquals(TrekStatus.NotComing, read(words, start + HOUR / 2).status()[MEERA])
        val joined = words + word(MEERA, TrekWordKind.Joined, start + 2 * MINUTE, RAVI to start)
        assertEquals("she changed her mind", TrekStatus.OnTrek, read(joined, start + HOUR / 2).status()[MEERA])
    }

    private fun assertEquals(message: String, expected: Any?, actual: Any?) = assertEquals(expected, actual, message)

    @Test
    fun `it is over when the last one has finished and not when the starter has`() {
        val words = mutableListOf(
            word(RAVI, TrekWordKind.Started, start, asked = setOf(MEERA)),
            word(MEERA, TrekWordKind.Joined, start + MINUTE, RAVI to start),
            word(RAVI, TrekWordKind.Finished, start + HOUR, RAVI to start, start),
        )
        val trek = read(words, start + HOUR + 1)
        assertEquals(mapOf(RAVI to TrekStatus.Finished, MEERA to TrekStatus.OnTrek), trek.status() - DEV)
        assertEquals(RAVI to start, trek?.starterId to trek?.startedAt)
        words += word(MEERA, TrekWordKind.Finished, start + 2 * HOUR, RAVI to start, start + MINUTE)
        assertNull(read(words, start + 2 * HOUR))
    }

    @Test
    fun `two starts are one trek and the earlier one counts`() {
        val words = listOf(
            word(MEERA, TrekWordKind.Started, start + 5, asked = setOf(RAVI, DEV)),
            word(RAVI, TrekWordKind.Started, start, asked = setOf(MEERA, DEV)),
        )
        val trek = read(words, start + 10)
        assertEquals(listOf(RAVI, MEERA), trek?.onTrek?.map { it.senderId })
        assertEquals(RAVI, trek?.starterId)
        assertEquals(2, trek?.questions?.size)
    }

    @Test
    fun `silence is shown after an hour and after twelve another trek can start`() {
        val words = mutableListOf(word(RAVI, TrekWordKind.Started, start))
        assertNull(read(words, start + HOUR)?.silentSince)
        assertEquals(start, read(words, start + HOUR + 1)?.silentSince)
        assertTrue(read(words, start + 12 * HOUR - 1) != null)
        assertNull(read(words, start + 12 * HOUR))
        words += word(MEERA, TrekWordKind.Started, start + 13 * HOUR)
        val all = setOf(RAVI, MEERA, DEV)
        assertEquals(
            listOf(SilentPerson(RAVI, start, start)), TrekHistory(words, DEV, all, start + 13 * HOUR).silent,
        )
        assertEquals(listOf(MEERA), read(words, start + 13 * HOUR)?.onTrek?.map { it.senderId })
        // The phone comes back and still records.
        words += word(RAVI, TrekWordKind.StillHere, start + 14 * HOUR, RAVI to start, start)
        assertEquals(setOf(RAVI, MEERA), read(words, start + 14 * HOUR)?.onTrek?.map { it.senderId }?.toSet())
        assertEquals(emptyList(), TrekHistory(words, DEV, all, start + 14 * HOUR).silent)
    }

    @Test
    fun `one silent person does not make the others silent`() {
        val words = listOf(
            word(RAVI, TrekWordKind.Started, start),
            word(MEERA, TrekWordKind.Joined, start + MINUTE, RAVI to start),
            word(MEERA, TrekWordKind.StillHere, start + 14 * HOUR, RAVI to start, start + MINUTE),
        )
        val trek = checkNotNull(read(words, start + 14 * HOUR))
        assertNull(trek.silentSince)
        assertEquals(listOf(start, null), trek.onTrek.map { it.silentSince })
    }

    @Test
    fun `somebody who was accepted later learns of the trek from the next sign`() {
        val words = listOf(
            word(MEERA, TrekWordKind.StillHere, start + HOUR, RAVI to start, start + MINUTE),
        )
        val trek = checkNotNull(read(words, start + HOUR))
        assertEquals(RAVI to start, trek.starterId to trek.startedAt)
        assertEquals(TrekStatus.OnTrek, trek.status()[MEERA])
        assertEquals(start + MINUTE, trek.people.first().since)
        assertEquals(TrekStatus.Unknown, trek.status()[DEV])
        val over = words + word(MEERA, TrekWordKind.Finished, start + 2 * HOUR, RAVI to start, start + MINUTE)
        assertNull(read(over, start + 2 * HOUR))
        assertNull(read(over.takeLast(1), start + 2 * HOUR), "only the end was heard")
    }

    @Test
    fun `a slow clock changes neither the answer nor who started`() {
        val words = listOf(
            word(RAVI, TrekWordKind.Started, start, asked = setOf(MEERA, DEV)),
            word(MEERA, TrekWordKind.Joined, start - 10 * MINUTE, RAVI to start),
            word(DEV, TrekWordKind.NotComing, start - HOUR, RAVI to start),
        )
        val trek = read(words, start + MINUTE)
        assertEquals(RAVI, trek?.starterId)
        assertEquals(mapOf(MEERA to TrekStatus.OnTrek, DEV to TrekStatus.NotComing), trek.status() - RAVI)
        val over = words + listOf(
            word(MEERA, TrekWordKind.Finished, start - 5 * MINUTE, RAVI to start, start),
            word(RAVI, TrekWordKind.Finished, start + 5 * MINUTE, RAVI to start, start),
        )
        assertNull(read(over, start + 6 * MINUTE))
    }

    @Test
    fun `older versions are counted in`() {
        val words = listOf(word(RAVI, TrekWordKind.OldStarted, start))
        val trek = checkNotNull(read(words, start + 20 * HOUR, heard = mapOf(RAVI to start + 20 * HOUR)))
        assertEquals(TrekStatus.NotAsked, trek.status()[DEV])
        assertTrue(trek.questions.isEmpty())
        assertNull(trek.silentSince)
        assertNull(read(words + word(RAVI, TrekWordKind.OldEnded, start + HOUR), start + HOUR))
    }

    @Test
    fun `both messages of a new version are one start and one end`() {
        val words = listOf(
            word(RAVI, TrekWordKind.Started, start), word(RAVI, TrekWordKind.OldStarted, start),
            word(RAVI, TrekWordKind.Finished, start + HOUR, RAVI to start, start),
            word(RAVI, TrekWordKind.OldEnded, start + HOUR),
        )
        assertEquals(1, read(words.take(2), start + 1)?.onTrek?.size)
        assertNull(read(words, start + HOUR))
        // Being heard at home does not mean that the trek goes on.
        assertNull(read(words.take(2), start + 13 * HOUR, heard = mapOf(RAVI to start + 13 * HOUR)))
    }

    @Test
    fun `who left the squad disappears and others go on`() {
        val words = listOf(
            word(RAVI, TrekWordKind.Started, start),
            word(MEERA, TrekWordKind.Joined, start + MINUTE, RAVI to start),
        )
        val trek = read(words, start + HOUR, present = setOf(MEERA, DEV))
        assertEquals(MEERA, trek?.starterId)
        assertEquals(setOf(MEERA, DEV), trek.status().keys)
        assertNull(read(words, start + HOUR, present = setOf(DEV)))
    }

    @Test
    fun `whoever finished can join again`() {
        val words = listOf(
            word(RAVI, TrekWordKind.Started, start),
            word(DEV, TrekWordKind.Joined, start + MINUTE, RAVI to start),
            word(DEV, TrekWordKind.Finished, start + 2 * MINUTE, RAVI to start, start + MINUTE),
        )
        val trek = checkNotNull(read(words, start + HOUR))
        assertFalse(trek.isMine)
        assertTrue(trek.isOpen)
        val again = words + word(DEV, TrekWordKind.Joined, start + 3 * MINUTE, RAVI to start)
        assertTrue(checkNotNull(read(again, start + HOUR)).isMine)
    }
}
