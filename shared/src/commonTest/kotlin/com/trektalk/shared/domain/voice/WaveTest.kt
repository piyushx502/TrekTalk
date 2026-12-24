package com.trektalk.shared.domain.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WaveTest {
    private fun Wave.addTone(strength: Int, samples: Int) =
        repeat(samples) { add((if (it % 2 == 0) strength else -strength).toShort()) }

    @Test
    fun `the bars follow the sound from the start to the end`() {
        val wave = Wave(samples = 4_000, count = 4)
        for (strength in listOf(0, 1_000, 8_000, 30_000)) wave.addTone(strength, 1_000)
        val bars = wave.bars()
        assertEquals(4, bars.size)
        assertEquals(0f, bars.first())
        assertEquals(1f, bars.last())
        assertEquals(bars.sorted(), bars)
        assertTrue(bars[1] in 0.3f..0.6f && bars[2] in 0.8f..0.99f, "$bars")
    }

    @Test
    fun `there are always as many bars as asked for`() {
        for (samples in listOf(0, 3, 39, 40, 41, 1_000, 2_880_000)) {
            val wave = Wave(samples.toLong(), 40)
            wave.addTone(20_000, samples)
            val bars = wave.bars()
            assertEquals(40, bars.size, "$samples")
            assertTrue(bars.all { it in 0f..1f })
        }
    }

    @Test
    fun `sound that is missing at the end is silent and too much is ignored`() {
        val short = Wave(1_000, 10).apply { addTone(20_000, 500) }.bars()
        assertTrue(short.take(5).all { it > 0.9f } && short.drop(5).all { it == 0f }, "$short")
        assertEquals(10, Wave(1_000, 10).apply { addTone(20_000, 5_000) }.bars().size)
    }

    @Test
    fun `the loudest and the quietest sample stay within the limits`() {
        val meter = LoudnessMeter()
        assertEquals(0f, meter.take())
        meter.add(Short.MIN_VALUE)
        assertEquals(1f, meter.take())
        meter.add(1)
        assertEquals(0f, meter.take())
    }
}
