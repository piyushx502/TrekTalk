package com.trektalk.shared.data.sos

import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.dialable
import com.trektalk.shared.domain.sos.isSameNumber
import com.trektalk.shared.storage.LocalSettings
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** How far one text got. The names are saved, so they must never change. */
@Serializable
internal enum class TextState {
    /** It did not go out, and is tried again. */
    @SerialName("waiting")
    Waiting,

    /** The phone has it. If the app does not know more, it must never send it again by itself. */
    @SerialName("handed")
    Handed,

    @SerialName("sent")
    Sent,

    @SerialName("failed")
    Failed,

    /** The app could not text when the SOS started, so the user presses send for all of this SOS. */
    @SerialName("byHand")
    ByHand,
}

/** [at] is in Unix seconds. A long text goes out in parts, and each of them has its own result. */
@Serializable
internal data class TextStep(
    val state: TextState, val at: Long, val attempt: Int = 0, val refusals: Int = 0, val hasPosition: Boolean = false,
    val goodParts: Int = 0, val badParts: Int = 0,
)

/** The texts of one SOS. Only an SOS that this version of the app has started has one. */
@Serializable
internal data class TextRecord(
    val sosId: Long,
    /** With [steps], how a record was saved while there was only one contact. Only read, see [upToDate]. */
    val number: String = "",
    val steps: Map<TextKind, TextStep> = emptyMap(),
    val endedAt: Long? = null,
    /** Numbers that the same SOS had before. */
    val earlierIds: Set<Long> = emptySet(),
    /** By the number that was texted, or should be. A contact who is removed stays, to hear "I am safe". */
    val people: Map<String, Map<TextKind, TextStep>> = emptyMap(),
    /** The app could not text, so the user presses send for all of this SOS. */
    val byHand: Boolean = false,
    /** The number of the newest try. No two tries of this SOS have the same, so a result always finds its own. */
    val tries: Int = 0,
    /** How many tries were repeated, and when the last of them was. All contacts share this pace. */
    val retries: Int = 0,
    val lastRetryAt: Long = 0,
    /** When a text last went out, which shows that there is signal. */
    val lastSentAt: Long = 0,
) {
    fun isAbout(id: Long) = id == sosId || id in earlierIds

    /**
     * Where the texts to this contact are noted. If the number is only written in another way now, that is where it was
     * texted before, or the same person would get the text again.
     */
    fun placeOf(number: String): String = people.entries.find { (texted, steps) ->
        val help = steps[TextKind.Help]?.state
        (help == TextState.Handed || help == TextState.Sent) && isSameNumber(texted, number)
    }?.key ?: dialable(number)

    fun steps(number: String): Map<TextKind, TextStep> = people[number].orEmpty()

    fun with(number: String, kind: TextKind, step: TextStep) =
        copy(people = people + (number to steps(number) + (kind to step)))

    /** A record from before the update, maybe of an SOS that goes on now. What was sent is not sent again. */
    fun upToDate(): TextRecord {
        if (number.isEmpty() && steps.isEmpty()) return this
        return copy(
            number = "", steps = emptyMap(),
            people = if (number.isEmpty()) people else people + (number to steps),
            byHand = steps[TextKind.Help]?.state == TextState.ByHand,
            tries = maxOf(tries, steps.values.maxOfOrNull { it.attempt } ?: 0),
        )
    }
}

/** Keeps the texts of the newest SOS between app starts, as one value, so that it can never be half saved. */
internal class TextRecords(private val settings: LocalSettings) {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): TextRecord? = settings.text(NAME)?.let {
        try {
            json.decodeFromString<TextRecord>(it).upToDate()
        } catch (_: SerializationException) {
            null // Without it nothing is sent, and the user can still press send.
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Returns only after it is really saved. */
    fun save(record: TextRecord?) = settings.setText(NAME, record?.let { json.encodeToString(it) }, safely = true)

    /**
     * When each text of the last half hour was given to the phone, one time for each part, in Unix seconds. It outlives
     * the record, because Android counts across every SOS.
     */
    var given: List<Long>
        get() = settings.text(GIVEN)?.split(',')?.mapNotNull { it.toLongOrNull() }.orEmpty()
        set(value) = settings.setText(GIVEN, value.joinToString(",").ifEmpty { null }, safely = true)

    /** The SOS that is being saved now, or null. Otherwise closing the app at this moment would lose its text. */
    var beginning: Long?
        get() = settings.text(BEGINNING)?.toLongOrNull()
        set(value) = settings.setText(BEGINNING, value?.toString(), safely = true)

    /** The user has seen the question about the permission. It is asked by itself only once. */
    var wasAsked: Boolean
        get() = settings.flag(ASKED)
        set(value) = settings.setFlag(ASKED, value)

    private companion object {
        const val NAME = "sosTexts"
        const val BEGINNING = "sosToText"
        const val ASKED = "askedToText"
        const val GIVEN = "sosTextsGiven"
    }
}
