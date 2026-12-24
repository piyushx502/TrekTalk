package com.trektalk.app.push

import android.content.Context
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
import com.trektalk.shared.data.push.Notice

/** Never the words of a message, a position or a phone number. */
data class NoticeWords(val title: String, val text: String? = null)

private const val MOST_NAMES = 3

fun Context.wordsOf(notice: Notice): NoticeWords = when (notice) {
    is Notice.NeedsHelp -> NoticeWords(getString(DesignR.string.needs_help, name(notice.name)), where(notice.squad))

    is Notice.OldSos -> NoticeWords(getString(R.string.notice_old_sos, name(notice.name)), where(notice.squad))

    is Notice.SosOver -> NoticeWords(getString(R.string.notice_sos_over, name(notice.name)))

    is Notice.SosSeen -> NoticeWords(getString(R.string.notice_sos_seen, name(notice.name)))

    is Notice.Messages -> NoticeWords(squad(notice.squad), messages(notice))

    is Notice.WantsToJoin -> NoticeWords(squad(notice.squad), getString(R.string.notice_request, notice.name))

    Notice.General.Sos -> NoticeWords(getString(R.string.notice_any_sos), getString(R.string.notice_open_now))

    Notice.General.Message -> NoticeWords(getString(R.string.notice_any_message))

    Notice.General.Request -> NoticeWords(getString(R.string.notice_any_request))

    Notice.General.OwnSosNews -> NoticeWords(getString(R.string.notice_own_news), getString(R.string.notice_open))

    Notice.General.SosNews -> NoticeWords(getString(R.string.notice_sos_news), getString(R.string.notice_open))

    Notice.Test -> NoticeWords(getString(R.string.notice_test), getString(R.string.notice_test_text))
}

/** What a locked screen shows if Android hides private content. Null if everybody may read all of it. */
fun Context.publicWordsOf(notice: Notice): NoticeWords? = when (notice) {
    is Notice.Messages -> NoticeWords(getString(R.string.notice_new_message))
    is Notice.WantsToJoin -> NoticeWords(getString(R.string.notice_any_request))
    else -> null
}

private fun Context.name(name: String?) = name ?: getString(DesignR.string.someone)
private fun Context.squad(squad: String?) = squad ?: getString(R.string.notice_squad)

private fun Context.where(squad: String?) =
    if (squad == null) getString(R.string.notice_where) else getString(R.string.notice_where_squad, squad)

private fun Context.messages(notice: Notice.Messages): String {
    val people = people(notice.names.map { name(it) })
    return when {
        notice.count > 1 -> getString(R.string.notice_messages, notice.count, people)
        notice.isVoice -> getString(R.string.notice_voice, people)
        else -> getString(R.string.notice_message, people)
    }
}

private fun Context.people(names: List<String>): String {
    if (names.size == 1) return names.single()
    if (names.size > MOST_NAMES) {
        val first = names.take(MOST_NAMES - 1)
        return getString(R.string.notice_more_people, first.joinToString(", "), names.size - first.size)
    }
    return getString(R.string.notice_people, names.dropLast(1).joinToString(", "), names.last())
}
