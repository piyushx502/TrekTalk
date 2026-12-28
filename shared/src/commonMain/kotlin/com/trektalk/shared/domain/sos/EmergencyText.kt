package com.trektalk.shared.domain.sos

import com.trektalk.shared.domain.trek.TrackPoint

/** What the app texts to the emergency contact by itself. */
sealed interface EmergencyText {
    /** [now] is in Unix seconds, to say how old the position is. */
    data class Help(val position: TrackPoint?, val now: Long) : EmergencyText
    data object Safe : EmergencyText
}

/** Each of them goes out once at most in an SOS. The names are saved, so they must never change. */
enum class TextKind {
    Help,

    /** The same words again, only if the first text had no position. */
    Position,
    Safe,
}

/** One try to send one text. A result that comes late must not be taken for that of a newer try. */
data class TextTicket(val sosId: Long, val kind: TextKind, val attempt: Int)

/** What became of a text that was given to the phone. */
enum class TextOutcome {
    /** The phone company took it. That does not mean that it was read. */
    Sent,

    /** It did not leave the phone, and will as soon as there is signal. */
    NoSignal,

    /** The network or the phone refused it. This often passes, but not always, for example without credit. */
    Refused,

    /** Trying again would change nothing. */
    Never,
}

/** Whether the phone could send a text now. */
enum class TextReadiness {
    Ready,

    /** The user has not allowed it. */
    NotAllowed,

    /** A tablet, or a version of the app that may not send texts at all. */
    Impossible,
    NoSim,

    /** There are two SIM cards, and the phone asks each time which one to use. */
    SimNotChosen,
}

/** Whether TrekTalk may text by itself. */
enum class TextAbility { Allowed, NotAllowed, Impossible }

/** What the SOS page says about the text to the emergency contact. */
sealed interface TextStatus {
    /** The user must press send. */
    data object ByHand : TextStatus

    /** If it [isSlow], the phone itself may be asking something, so nothing may depend on it. */
    data class Sending(val isSlow: Boolean = false) : TextStatus
    data object Trying : TextStatus
    data object Failed : TextStatus

    /** The app was closed before the result was known, or the phone never told it. */
    data object Unknown : TextStatus

    /** [at] is in Unix seconds. */
    data class Sent(val at: Long, val hasPosition: Boolean) : TextStatus
}

/** What became of the text to one contact. */
data class ContactText(val contact: SosContact, val status: TextStatus)

/** One word for all of them, for what is said about the whole SOS. With one contact it is that contact's. */
fun List<ContactText>.together(): TextStatus {
    singleOrNull()?.let { return it.status }
    val all = map { it.status }
    val sent = all.filterIsInstance<TextStatus.Sent>()
    val sending = all.filterIsInstance<TextStatus.Sending>()
    return when {
        sent.isNotEmpty() -> TextStatus.Sent(sent.minOf { it.at }, sent.all { it.hasPosition })
        sending.isNotEmpty() -> TextStatus.Sending(isSlow = sending.all { it.isSlow })
        TextStatus.Trying in all -> TextStatus.Trying
        TextStatus.Unknown in all -> TextStatus.Unknown
        TextStatus.Failed in all -> TextStatus.Failed
        else -> TextStatus.ByHand
    }
}

/** How the user is asked whether the app may text. Never during an SOS. */
enum class TextAsk {
    No,

    /** First the app says what it is for, then Android asks. */
    Explain,

    /** The app has just said it where the number was typed, so only Android's question is left. */
    OnlyAndroid,
}

/** The number without spaces and brackets, or empty if there is no digit in it. */
fun dialable(number: String): String {
    val digits = number.filter { it in '0'..'9' }
    return if (digits.isNotEmpty() && number.substringBefore(digits.first()).contains('+')) "+$digits" else digits
}
