package com.trektalk.squad.view.components

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.momentText
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.EventKind
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.squad.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@get:DrawableRes
internal val Reaction.icon: Int
    get() = when (this) {
        Reaction.Thumb -> R.drawable.ic_chat_thumb
        Reaction.Heart -> R.drawable.ic_chat_heart
        Reaction.Smile -> R.drawable.ic_chat_smile
        Reaction.Sun -> R.drawable.ic_chat_sun
        Reaction.Flag -> R.drawable.ic_chat_flag
        Reaction.Warning -> DesignR.drawable.ic_warning
    }

@get:StringRes
internal val Reaction.label: Int
    get() = when (this) {
        Reaction.Thumb -> R.string.chat_thumb
        Reaction.Heart -> R.string.chat_heart
        Reaction.Smile -> R.string.chat_smile
        Reaction.Sun -> R.string.chat_sun
        Reaction.Flag -> R.string.chat_flag
        Reaction.Warning -> R.string.chat_careful
    }

@Composable
internal fun ChatPerson.shownName(): String = when {
    isMe -> stringResource(R.string.squad_you)
    else -> name.ifBlank { stringResource(DesignR.string.someone) }
}

private fun dayOf(seconds: Long): LocalDate =
    Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).toLocalDate()

private fun daysAgo(time: Long, now: Long): Long = ChronoUnit.DAYS.between(dayOf(time), dayOf(now))

private fun Context.format(time: Long, flags: Int): String = DateUtils.formatDateTime(this, time * 1000, flags)

/** The time of day, as the phone shows it. */
@Composable
internal fun clockText(time: Long): String = LocalContext.current.format(time, DateUtils.FORMAT_SHOW_TIME)

/** Above the messages of one day. */
@Composable
internal fun dayText(time: Long, now: Long): String = when (daysAgo(time, now)) {
    0L -> stringResource(R.string.chat_today)
    1L -> stringResource(R.string.chat_yesterday)
    else -> LocalContext.current.format(time, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE)
}

/** Short, for the list: the time today, then the day. */
@Composable
internal fun shortTimeText(time: Long, now: Long): String = when (daysAgo(time, now)) {
    0L -> clockText(time)

    1L -> stringResource(R.string.chat_yesterday)

    in 2L..6L -> LocalContext.current.format(time, DateUtils.FORMAT_SHOW_WEEKDAY)

    else -> LocalContext.current.format(
        time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR,
    )
}

/** Minutes and seconds, such as 0:12. */
@Composable
internal fun lengthText(seconds: Int): String = stringResource(R.string.chat_length, seconds / 60, seconds % 60)

/** The same for screen readers, which would take 0:12 for a time of day. */
@Composable
internal fun spokenLength(seconds: Int): String = pluralStringResource(R.plurals.chat_seconds, seconds, seconds)

@Composable
internal fun ChatEntry.Event.text(): String {
    // Without a name it is about this phone.
    val who = name?.ifBlank { stringResource(DesignR.string.someone) }
    return when (kind) {
        EventKind.Joined -> about(who, R.string.chat_joined, R.string.chat_you_joined)
        EventKind.Left -> about(who, R.string.chat_left, R.string.chat_you_left)
        EventKind.TrekStarted -> about(who, R.string.chat_trek_started, R.string.chat_you_started)
        EventKind.TrekJoined -> about(who, R.string.chat_trek_joined, R.string.chat_you_joined_trek)
        EventKind.TrekEnded -> about(who, R.string.chat_trek_ended, R.string.chat_you_ended)
        EventKind.TrekSilent -> if (who == null) {
            stringResource(R.string.chat_you_silent, momentText(time))
        } else {
            stringResource(R.string.chat_trek_silent, who, momentText(time))
        }
        EventKind.Gap -> stringResource(R.string.chat_gap)
    }
}

@Composable
internal fun about(who: String?, @StringRes other: Int, @StringRes own: Int): String =
    if (who == null) stringResource(own) else stringResource(other, who)

/** A message in one line, as in the list, in a quote and in the answer that is being written. */
@Composable
internal fun ChatBody?.shortText(): String = when (this) {
    null -> stringResource(R.string.chat_not_available)

    is ChatBody.Text -> text

    is ChatBody.Voice ->
        stringResource(
            if (isLiveTalk) R.string.chat_live_with_length else R.string.chat_voice_with_length, lengthText(seconds),
        )

    is ChatBody.Photo -> text.ifEmpty { stringResource(R.string.chat_photo) }

    is ChatBody.Place -> text.ifEmpty { stringResource(R.string.chat_place) }

    ChatBody.Deleted -> stringResource(R.string.chat_deleted)
}

@Composable
internal fun ChatBody?.spokenText(): String = when {
    this is ChatBody.Voice -> stringResource(
        if (isLiveTalk) R.string.chat_live_spoken else R.string.chat_voice_spoken, spokenLength(seconds),
    )

    this is ChatBody.Photo && text.isNotEmpty() -> stringResource(R.string.chat_photo_spoken, text)

    this is ChatBody.Place && text.isNotEmpty() -> stringResource(R.string.chat_place_spoken, text)

    else -> shortText()
}

/** A sign before a message in one line, because its words alone do not say what it is. */
@get:DrawableRes
internal val ChatBody?.sign: Int?
    get() = when (this) {
        is ChatBody.Voice -> R.drawable.ic_chat_mic
        is ChatBody.Photo -> R.drawable.ic_chat_photo
        is ChatBody.Place -> R.drawable.ic_chat_place
        else -> null
    }

/** The words that somebody wrote, or null if there are none. */
internal val ChatBody.words: String?
    get() = when (this) {
        is ChatBody.Text -> text
        is ChatBody.Photo -> text
        is ChatBody.Place -> text
        is ChatBody.Voice, ChatBody.Deleted -> null
    }?.ifEmpty { null }

@Composable
internal fun SendState.text(): String = stringResource(
    when (this) {
        SendState.Waiting -> R.string.chat_waiting
        SendState.WaitingForAllowance -> R.string.chat_waiting_allowance
        SendState.Sent -> R.string.chat_sent
        SendState.Read -> R.string.chat_read
        SendState.Failed -> R.string.chat_not_sent
    },
)

/** All that a screen reader says about a message, because the ticks and the sides of the page say it only to eyes. */
@Composable
internal fun ChatEntry.Message.spoken(): String {
    val says = stringResource(R.string.chat_says, person.shownName(), body.spokenText())
    val new = if ((body as? ChatBody.Voice)?.isNew == true) stringResource(R.string.chat_is_new) else null
    val reactions = reactions.map {
        stringResource(R.string.chat_reaction_from, stringResource(it.reaction.label), names(it.people))
    }
    return (listOfNotNull(says, new, clockText(time), state?.text()) + reactions).joinToString(". ")
}

@Composable
internal fun names(people: List<ChatPerson>): String = people.map { it.shownName() }.joinToString()

/** Whether [dayText] says today or yesterday. */
internal fun isRecentDay(time: Long, now: Long): Boolean = daysAgo(time, now) in 0L..1L

/** Whether [time] is on a later day. */
internal fun isDeletedLater(time: Long, now: Long): Boolean = daysAgo(time, now) < 0L
