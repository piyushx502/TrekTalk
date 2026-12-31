package com.trektalk.shared.domain.squad

import com.trektalk.shared.domain.message.MessageId

/** After this long without a sign, the row of a person says since when. */
const val SILENT_SECONDS = 60 * 60L

/** After this long without a sign from anybody, the squad can start another trek. */
const val TREK_LASTS_SECONDS = 12 * 60 * 60L

/** What somebody said about a trek with the squad. The names are saved. */
enum class TrekWordKind {
    Started,
    Joined,
    NotComing,
    Finished,
    StillHere,

    /** From versions that did not know that a trek belongs to the whole squad. Newer ones still send both. */
    OldStarted,
    OldEnded,
}

/**
 * One thing that somebody said. All times are in Unix seconds, and 0 means that it was not said. [startedAt] and
 * [starterId] are the trek it is about, and [since] is when the person began.
 */
data class TrekWord(
    val id: MessageId,
    val kind: TrekWordKind,
    val time: Long,
    val starterId: Long = 0,
    val startedAt: Long = 0,
    val since: Long = 0,
    val asked: Set<Long> = emptySet(),
) {
    /** Nobody can join or finish before it began. So a slow clock does not change who started. */
    val moment: Long get() = maxOf(time, startedAt, since)
}

enum class TrekStatus {
    OnTrek,
    Finished,
    NotComing,
    NoAnswer,
    NotAsked,

    /** This phone was not in the squad yet when the trek began, so it does not know who was asked. */
    Unknown,
}

/** [senderId] belongs to a member of the squad, or to this phone if [isMe]. */
data class TrekPerson(
    val senderId: Long,
    val isMe: Boolean,
    val status: TrekStatus,
    /** When the [status] began. Null if nobody knows. */
    val since: Long? = null,
    /** Only for somebody on the trek who has been silent for too long. */
    val silentSince: Long? = null,
)

/** Somebody started and asked others to come. */
data class TrekQuestion(val id: MessageId, val time: Long, val isForMe: Boolean)

/** A trek that is running. */
data class SquadTrek(
    val startedAt: Long,
    /** Null if that person is no longer in the squad. */
    val starterId: Long?,
    /** Everybody in the squad. Those on the trek come first, in the order in which they began. */
    val people: List<TrekPerson>,
    /** The oldest first. Those of this phone are not among them. */
    val questions: List<TrekQuestion> = emptyList(),
) {
    val onTrek: List<TrekPerson> get() = people.filter { it.status == TrekStatus.OnTrek }
    val me: TrekPerson? get() = people.find { it.isMe }
    val isMine: Boolean get() = me?.status == TrekStatus.OnTrek

    /** This phone has neither joined nor said no. */
    val isOpen: Boolean get() = me?.status.let { it != TrekStatus.OnTrek && it != TrekStatus.NotComing }

    /** The last sign of anybody, if all have been silent for too long. */
    val silentSince: Long? get() = onTrek.map { it.silentSince ?: return null }.maxOrNull()
}

/** Somebody never finished, and the squad has started another trek since. [time] is the last sign. */
data class SilentPerson(val senderId: Long, val since: Long, val time: Long)

/** How long one person was on a trek. */
private class Stay(val senderId: Long, val since: Long, var sign: Long, val isOld: Boolean) {
    var end: Long? = null
    val until: Long get() = end ?: (sign + TREK_LASTS_SECONDS)

    fun isOpen(now: Long) = end == null && until > now

    fun heardAt(time: Long) {
        sign = maxOf(sign, time)
    }
}

/**
 * Works out from [all] that was said which treks there were. There is no number for a trek, so that two people who
 * start at once are on the same one without doing anything: it is everybody whose times overlap. The order in which the
 * words arrive does not matter.
 */
class TrekHistory(
    private val all: List<TrekWord>,
    private val ownId: Long,
    /** The sender IDs of everybody in the squad. What others said does not count any more. */
    private val present: Set<Long>,
    private val now: Long,
    /** When somebody was last heard. Counts only for older versions, which do not say that they are still there. */
    private val heard: Map<Long, Long> = emptyMap(),
) {
    /** The [stays] on one trek, the earliest first. */
    private class Together(val stays: List<Stay>) {
        val from: Long = stays.first().since
        val until: Long = stays.maxOf { it.until }
    }

    private val words = all.filter { it.id.senderId in present }.sortedWith(BY_MOMENT)
    private val treks: List<Together> = together(words.groupBy { it.id.senderId }.flatMap { staysOf(it.value) })

    private fun staysOf(words: List<TrekWord>): List<Stay> {
        val stays = mutableListOf<Stay>()
        for (word in words) {
            val open = stays.lastOrNull()?.takeIf { it.end == null }
            when (word.kind) {
                TrekWordKind.Started, TrekWordKind.Joined, TrekWordKind.OldStarted ->
                    if (open != null && word.moment < open.until) {
                        open.heardAt(word.moment)
                    } else {
                        val isOld = word.kind == TrekWordKind.OldStarted
                        stays += Stay(word.id.senderId, word.moment, word.moment, isOld)
                    }

                TrekWordKind.StillHere ->
                    if (open != null) {
                        open.heardAt(word.moment)
                    } else if (stays.none { word.since < it.until }) {
                        // This phone was not in the squad when they began.
                        stays += Stay(word.id.senderId, word.since, word.moment, isOld = false)
                    }

                TrekWordKind.Finished, TrekWordKind.OldEnded ->
                    if (open != null) {
                        open.end = word.moment
                    } else if (word.since > 0 && stays.none { word.since <= it.until }) {
                        stays += Stay(word.id.senderId, word.since, word.moment, isOld = false)
                            .also { it.end = word.moment }
                    }

                TrekWordKind.NotComing -> Unit
            }
        }
        val last = stays.lastOrNull()
        if (last != null && last.end == null && last.isOld) last.heardAt(heard[last.senderId] ?: 0)
        return stays
    }

    private fun together(stays: List<Stay>): List<Together> {
        val found = mutableListOf<Together>()
        for (stay in stays.sortedWith(compareBy({ it.since }, { it.senderId }))) {
            val last = found.lastOrNull()
            if (last != null && stay.since <= last.until) {
                found[found.lastIndex] = Together(last.stays + stay)
            } else {
                found += Together(listOf(stay))
            }
        }
        return found
    }

    /** Null if nobody is on a trek. */
    val running: SquadTrek? by lazy {
        treks.lastOrNull()?.takeIf { trek -> trek.stays.any { it.isOpen(now) } }?.let(::describe)
    }

    /** The people who stay behind in an earlier trek, because they never finished it. */
    val silent: List<SilentPerson> by lazy {
        treks.dropLast(1).flatMap { it.stays }.filter { it.end == null }
            .map { SilentPerson(it.senderId, it.since, it.sign) }
    }

    private fun describe(trek: Together): SquadTrek {
        // Those who began it may have left the squad.
        val began = words.filter { it.moment in trek.from..trek.until && it.startedAt > 0 }.minOfOrNull { it.startedAt }
        val time = minOf(trek.from, began ?: trek.from)..trek.until
        val said = words.filter { it.moment in time }
        val starts = trek.stays.map { it.since to it.senderId } +
            said.filter { it.startedAt > 0 && it.starterId in present }.map { it.startedAt to it.starterId }
        val (startedAt, starterId) = starts.minWith(compareBy({ it.first }, { it.second }))
        // Whoever was asked stays so, also after the one who asked has left.
        val asking = all.filter { it.kind == TrekWordKind.Started && it.moment in time }.sortedWith(BY_MOMENT)
        val knowsStart = asking.isNotEmpty() || trek.stays.any { it.isOld }
        val people = present.map { senderId ->
            person(
                senderId,
                stay = trek.stays.lastOrNull { it.senderId == senderId },
                no = said.lastOrNull { it.id.senderId == senderId && it.kind == TrekWordKind.NotComing },
                question = asking.firstOrNull { senderId in it.asked },
                knowsStart = knowsStart,
            )
        }
        return SquadTrek(
            startedAt, starterId,
            people.sortedWith(compareBy({ it.status }, { it.since ?: Long.MAX_VALUE }, { it.senderId })),
            asking.filter { it.id.senderId != ownId && it.id.senderId in present }
                .map { TrekQuestion(it.id, it.time, ownId in it.asked) },
        )
    }

    /** Whoever was on the trek counts as such, whatever else they said. Then a [no] counts, then the [question]. */
    private fun person(
        senderId: Long, stay: Stay?, no: TrekWord?, question: TrekWord?, knowsStart: Boolean,
    ): TrekPerson {
        val isMe = senderId == ownId
        return when {
            stay != null && stay.end == null -> TrekPerson(
                senderId, isMe, TrekStatus.OnTrek, stay.since, stay.sign.takeIf { now - it > SILENT_SECONDS },
            )
            stay != null -> TrekPerson(senderId, isMe, TrekStatus.Finished, stay.end)
            no != null -> TrekPerson(senderId, isMe, TrekStatus.NotComing, no.time)
            question != null -> TrekPerson(senderId, isMe, TrekStatus.NoAnswer, question.time)
            knowsStart -> TrekPerson(senderId, isMe, TrekStatus.NotAsked)
            else -> TrekPerson(senderId, isMe, TrekStatus.Unknown)
        }
    }

    private companion object {
        val BY_MOMENT = compareBy<TrekWord>({ it.moment }, { it.id.session }, { it.id.seq.toUInt() })
    }
}
