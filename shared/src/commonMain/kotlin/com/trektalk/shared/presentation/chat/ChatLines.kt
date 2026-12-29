package com.trektalk.shared.presentation.chat

import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.trek.dayOf
import kotlinx.datetime.TimeZone

/** What stands below each other in a chat. Each has a [key] of its own, so that nothing jumps when others come. */
sealed interface ChatLine {
    val key: String

    /** The first line of every chat: how long messages are kept. */
    data object Start : ChatLine {
        override val key = "start"
    }

    /** [time] is that of the first entry of the day. */
    data class Day(val time: Long) : ChatLine {
        override val key = "day $time"
    }

    /** Above the first message that was unread when the chat was opened. */
    data class New(val count: Int) : ChatLine {
        override val key = "new"
    }

    /** The person is shown only with the first of several messages in a row. */
    data class Message(val message: ChatEntry.Message, val isFirst: Boolean) : ChatLine {
        override val key = message.id.key()
    }

    data class Event(val event: ChatEntry.Event, override val key: String) : ChatLine

    data class Sos(val sos: ChatEntry.Sos) : ChatLine {
        override val key = "sos ${sos.senderId} ${sos.sosId}"
    }
}

/** Where the line with the number of new messages stands. It stays there while the chat is read. */
data class NewMark(val before: MessageId, val count: Int)

/** Tells it apart from every other message, also in a list. */
fun MessageId.key() = "$senderId.$session.$seq"

/** The same text again as an identity, or null if it is none. */
fun messageIdOf(key: String?): MessageId? {
    val parts = key?.split('.') ?: return null
    if (parts.size != 3) return null
    return MessageId(
        parts[0].toLongOrNull() ?: return null, parts[1].toIntOrNull() ?: return null,
        parts[2].toIntOrNull() ?: return null,
    )
}

/** The entries with their days and the line for what is new, the oldest first. */
internal fun chatLines(entries: List<ChatEntry>, new: NewMark?, zone: TimeZone): List<ChatLine> =
    buildList(entries.size + 16) {
        add(ChatLine.Start)
        var day: Any? = null
        // The person of the message just above.
        var above: Long? = null
        val events = mutableMapOf<String, Int>()
        for (entry in entries) {
            val today = dayOf(entry.time * 1000, zone)
            if (today != day) {
                add(ChatLine.Day(entry.time))
                day = today
                above = null
            }
            when (entry) {
                is ChatEntry.Message -> {
                    if (entry.id == new?.before) {
                        add(ChatLine.New(new.count))
                        above = null
                    }
                    add(ChatLine.Message(entry, isFirst = above != entry.person.key))
                    above = entry.person.key
                }

                is ChatEntry.Sos -> {
                    add(ChatLine.Sos(entry))
                    above = null
                }

                is ChatEntry.Event -> {
                    // Two people with the same name can join in the same second.
                    val key = "event ${entry.time} ${entry.kind} ${entry.name}"
                    val count = events.getOrElse(key) { 0 }
                    events[key] = count + 1
                    add(ChatLine.Event(entry, "$key $count"))
                    above = null
                }
            }
        }
    }
