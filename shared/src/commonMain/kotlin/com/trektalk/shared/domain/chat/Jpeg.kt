package com.trektalk.shared.domain.chat

private const val START_OF_IMAGE = 0xD8
private const val END_OF_IMAGE = 0xD9
private const val START_OF_SCAN = 0xDA

/** These have no content, so no length follows. */
private val WITHOUT_LENGTH = (0xD0..0xD7).toSet() + 0x01

/** A frame says how large the picture is. In this range, these three mean something else. */
private val FRAMES = (0xC0..0xCF).toSet() - setOf(0xC4, 0xC8, 0xCC)

/**
 * Width and height of a JPEG, as its header says. Null if [bytes] are anything else. Members send these bytes, and
 * nothing in them can be trusted.
 */
fun jpegSize(bytes: ByteArray): Pair<Int, Int>? {
    fun byte(at: Int) = bytes.getOrNull(at)?.let { it.toInt() and 0xFF } ?: -1
    fun number(at: Int) = if (at + 1 < bytes.size) (byte(at) shl 8) or byte(at + 1) else -1
    if (byte(0) != 0xFF || byte(1) != START_OF_IMAGE) return null
    var at = 2
    // Every step goes forward, so this ends with the bytes at the latest.
    while (byte(at) == 0xFF) {
        val marker = byte(at + 1)
        when (marker) {
            // A marker may have more than one FF before it.
            0xFF -> at++

            in WITHOUT_LENGTH -> at += 2

            in FRAMES -> {
                val height = number(at + 5)
                val width = number(at + 7)
                return if (number(at + 2) >= 8 && width > 0 && height > 0) width to height else null
            }

            -1, 0, START_OF_IMAGE, END_OF_IMAGE, START_OF_SCAN -> return null

            else -> {
                val length = number(at + 2)
                if (length < 2) return null
                at += 2 + length
            }
        }
    }
    return null
}
