package com.trektalk.shared.domain.chat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JpegTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
    private val start = bytes(0xFF, 0xD8)

    /** 1280 wide and 960 high. */
    private fun frame(marker: Int) = bytes(0xFF, marker, 0, 11, 8, 3, 0xC0, 5, 0, 1, 1, 0x11, 0)
    private val facts = bytes(0xFF, 0xE0, 0, 6, 1, 2, 3, 4)
    private val rest = bytes(0xFF, 0xDA, 0, 2, 1, 2, 3, 0xFF, 0xD9)

    @Test
    fun theSizeIsInTheFirstFrame() {
        for (marker in listOf(0xC0, 0xC1, 0xC2)) {
            assertEquals(1_280 to 960, jpegSize(start + facts + frame(marker) + rest))
        }
        assertEquals(1_280 to 960, jpegSize(start + bytes(0xFF, 0xFF) + frame(0xC0) + rest), "with filling")
        // A frame inside the facts, as of a small preview, does not count.
        val preview = bytes(0xFF, 0xE1, 0, 13, 0xFF, 0xC0, 0, 11, 8, 0, 1, 0, 1, 1, 1)
        assertEquals(1_280 to 960, jpegSize(start + preview + frame(0xC0) + rest))
    }

    @Test
    fun anythingElseHasNoSize() {
        val wrong = listOf(
            ByteArray(0), bytes(0xFF), start, start + facts, facts + frame(0xC0), start + rest + frame(0xC0),
            start + frame(0xC4), start + bytes(0xFF, 0xE0, 0, 0) + frame(0xC0), start + bytes(0xFF, 0xE0, 0, 1),
            start + bytes(0xFF, 0xE0, 0xFF, 0xFF) + frame(0xC0), start + bytes(0) + frame(0xC0),
            start + bytes(0xFF, 0xC0, 0, 11, 8, 0, 0, 5, 0, 1, 1, 0x11, 0), start + ByteArray(90_000) { -1 },
        )
        wrong.forEachIndexed { i, bytes -> assertNull(jpegSize(bytes), "$i") }
        val real = start + facts + frame(0xC0)
        for (size in 0 until (start + facts).size + 9) assertNull(jpegSize(real.copyOf(size)), "$size")
    }

    @Test
    fun oddBytesAreNoTrouble() {
        val random = Random(1)
        repeat(20_000) {
            jpegSize(start + bytes(0xFF, random.nextInt(256)) + random.nextBytes(random.nextInt(60)))
            jpegSize(ByteArray(40) { if (random.nextBoolean()) -1 else random.nextInt(256).toByte() })
        }
    }
}
