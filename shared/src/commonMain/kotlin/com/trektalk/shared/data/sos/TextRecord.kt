package com.trektalk.shared.data.sos

import com.trektalk.shared.domain.sos.TextKind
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
    /** Who got the first text, or who should get it. */
    val number: String = "",
    val steps: Map<TextKind, TextStep> = emptyMap(),
    val endedAt: Long? = null,
    /** Numbers that the same SOS had before. */
    val earlierIds: Set<Long> = emptySet(),
) {
    fun isAbout(id: Long) = id == sosId || id in earlierIds
    operator fun get(kind: TextKind): TextStep? = steps[kind]
    fun with(kind: TextKind, step: TextStep) = copy(steps = steps + (kind to step))
}

/** Keeps the texts of the newest SOS between app starts, as one value, so that it can never be half saved. */
internal class TextRecords(private val settings: LocalSettings) {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): TextRecord? = settings.text(NAME)?.let {
        try {
            json.decodeFromString<TextRecord>(it)
        } catch (_: SerializationException) {
            null // Without it nothing is sent, and the user can still press send.
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Returns only after it is really saved. */
    fun save(record: TextRecord?) = settings.setText(NAME, record?.let { json.encodeToString(it) }, safely = true)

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
    }
}
