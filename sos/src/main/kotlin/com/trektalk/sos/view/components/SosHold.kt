package com.trektalk.sos.view.components

import androidx.annotation.StringRes
import androidx.compose.ui.unit.IntRect
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.sos.R
import kotlin.math.ceil

/** The card appears after this long, so that a short touch shows nothing. */
private const val CARD_AFTER_MILLIS = 1_000

/**
 * One press of the SOS button. Who gets the SOS decides how long it is held, and neither changes under the finger.
 * If no squad was chosen for a trek, it takes longer and a card explains it.
 */
internal data class SosHold(val audience: SosAudience, val squadCount: Int, val isOnTrek: Boolean = false) {
    private val isForAll = audience == SosAudience.AllSquads

    val millis: Int get() = if (isForAll) 5_000 else 3_000

    fun hasCard(progress: Float): Boolean = isForAll && progress < 1f && progress * millis >= CARD_AFTER_MILLIS

    /** The small part keeps a whole second from being rounded up. */
    fun secondsLeft(progress: Float): Int = ceil((1 - progress) * millis / 1000 - 0.001f).toInt().coerceAtLeast(1)

    /** What to say if it was let go too early. */
    @get:StringRes
    val tooShort: Int
        get() = when (audience) {
            SosAudience.AllSquads -> if (squadCount == 1) R.string.sos_hold_one else R.string.sos_hold_all
            SosAudience.EmergencyContact -> R.string.sos_hold_contact
            SosAudience.TrekSquad, SosAudience.Nobody -> R.string.sos_hold
        }

    /** What to say before it is sent with a screen reader. */
    @get:StringRes
    val question: Int
        get() = when (audience) {
            SosAudience.AllSquads -> when {
                isOnTrek && squadCount == 1 -> R.string.sos_question_text
                isOnTrek -> R.string.sos_question_none_chosen
                squadCount == 1 -> R.string.sos_question_one
                else -> R.string.sos_question_all
            }
            SosAudience.EmergencyContact -> R.string.sos_question_contact
            SosAudience.TrekSquad -> R.string.sos_question_text
            SosAudience.Nobody -> R.string.sos_question_nobody
        }
}

/** Where the card is in the window, in pixels, and how large its text can be there. */
internal data class CardPlace(val left: Int, val top: Int, val width: Int, val textScale: Float)

/** Smaller than this, the text could not be read outdoors. */
private const val LEAST_SCALE = 0.8f

/**
 * Finds a place for the card in the [room] that never covers the [button]: at the top, away from the hand if possible.
 * If there is too little room for the phone's own text size, the text gets as much smaller as it must.
 */
internal fun placeCard(
    room: IntRect,
    button: IntRect,
    gap: Int,
    widest: Int,
    textScale: Float,
    heightOf: (width: Int, textScale: Float) -> Int,
): CardPlace {
    val above = room.copy(bottom = minOf(room.bottom, button.top - gap))
    val below = room.copy(top = maxOf(room.top, button.bottom + gap))
    val left = room.copy(right = minOf(room.right, button.left - gap))
    val right = room.copy(left = maxOf(room.left, button.right + gap))
    // The hand comes from below, so a card below the button is the last choice, unless the button is at the top.
    val isButtonHigh = button.center.y < room.center.y
    val parts = if (isButtonHigh) listOf(below, left, right, above) else listOf(above, left, right, below)
    val least = minOf(LEAST_SCALE, textScale)
    val places = parts.filter { it.width > 0 && it.height > 0 }.map { part ->
        val width = minOf(part.width, widest)
        val scale = generateSequence(textScale) { it - 0.1f }.takeWhile { it >= least - 0.01f }
            .firstOrNull { heightOf(width, it) <= part.height }
        CardPlace(part.left + (part.width - width) / 2, part.top, width, scale ?: 0f)
    }
    val enough = minOf(textScale, LARGE_TEXT)
    val best = places.firstOrNull { it.textScale >= enough } ?: places.maxByOrNull { it.textScale }
        ?: CardPlace(room.left, room.top, minOf(room.width, widest).coerceAtLeast(0), 0f)
    return best.copy(textScale = best.textScale.coerceAtLeast(least))
}
