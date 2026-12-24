package com.trektalk.shared.domain.squad

/** Letters of a squad's name. */
const val MAX_SQUAD_NAME = 30

/** How many colours there are to choose from. The app decides what they look like. */
const val SQUAD_COLORS = 6

/** The largest picture that a phone sends or accepts. */
const val MAX_PICTURE_BYTES = 15_000

/** One line without control characters, and not too long. Everything that is typed or received goes through this. */
fun cleanSquadName(text: String): String =
    text.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(MAX_SQUAD_NAME).trim()

/** The colour of a squad that nobody has chosen one for. The same on every phone. */
fun usualColor(roomId: String): Int = roomId.hashCode().mod(SQUAD_COLORS)

/** A small square picture, as an image file. [version] is the server's count of changes. */
class SquadPicture(val version: Int, val bytes: ByteArray) {
    override fun equals(other: Any?) = other is SquadPicture && version == other.version &&
        bytes.contentEquals(other.bytes)
    override fun hashCode() = 31 * version + bytes.contentHashCode()
}

/** What everyone in a squad sees of it. The [name] is empty until somebody chose one. */
data class SquadLook(val name: String, val color: Int, val picture: SquadPicture? = null)

sealed interface PictureChange {
    data object Keep : PictureChange
    data object Remove : PictureChange
    class New(val bytes: ByteArray) : PictureChange
}
