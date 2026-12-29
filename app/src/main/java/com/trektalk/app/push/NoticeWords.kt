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

    is Notice.Photos -> NoticeWords(squad(notice.squad), photos(notice) + " " + save(notice))

    is Notice.WantsToJoin -> NoticeWords(squad(notice.squad), getString(R.string.notice_request, notice.name))

    is Notice.TrekStarts -> if (notice.isAsked) {
        NoticeWords(
            getString(R.string.notice_trek_starts, name(notice.name), squad(notice.squad)),
            getString(R.string.notice_trek_question),
        )
    } else {
        NoticeWords(squad(notice.squad), getString(R.string.notice_trek_started, name(notice.name)))
    }

    Notice.General.Sos -> NoticeWords(getString(R.string.notice_any_sos), getString(R.string.notice_open_now))

    Notice.General.Message -> NoticeWords(getString(R.string.notice_any_message))

    Notice.General.Request -> NoticeWords(getString(R.string.notice_any_request))

    Notice.General.Trek -> NoticeWords(getString(R.string.notice_any_trek))

    Notice.General.OwnSosNews -> NoticeWords(getString(R.string.notice_own_news), getString(R.string.notice_open))

    Notice.General.SosNews -> NoticeWords(getString(R.string.notice_sos_news), getString(R.string.notice_open))

    Notice.Test -> NoticeWords(getString(R.string.notice_test), getString(R.string.notice_test_text))
}

/** What a locked screen shows if Android hides private content. Null if everybody may read all of it. */
fun Context.publicWordsOf(notice: Notice): NoticeWords? = when (notice) {
    is Notice.Messages -> NoticeWords(getString(R.string.notice_new_message))
    is Notice.Photos -> NoticeWords(photos(notice))
    is Notice.WantsToJoin -> NoticeWords(getString(R.string.notice_any_request))
    is Notice.TrekStarts -> NoticeWords(getString(R.string.notice_any_trek))
    else -> null
}

private fun Context.name(name: String?) = name ?: getString(DesignR.string.someone)
private fun Context.squad(squad: String?) = squad ?: getString(R.string.notice_squad)

private fun Context.where(squad: String?) =
    if (squad == null) getString(R.string.notice_where) else getString(R.string.notice_where_squad, squad)

private fun Context.messages(notice: Notice.Messages): String {
    val people = people(notice.names.map { name(it) })
    if (notice.count > 1) return getString(R.string.notice_messages, notice.count, people)
    val text = when (notice.kind) {
        Notice.Messages.Kind.Any -> R.string.notice_message
        Notice.Messages.Kind.Voice -> R.string.notice_voice
        Notice.Messages.Kind.Photo -> R.string.notice_photo
        Notice.Messages.Kind.Place -> R.string.notice_place
    }
    return getString(text, people)
}

private fun Context.photos(notice: Notice.Photos): String {
    val words = when (notice.until) {
        Notice.Photos.Until.Today -> R.plurals.notice_photos_today
        Notice.Photos.Until.ByTomorrow -> R.plurals.notice_photos_by_tomorrow
        Notice.Photos.Until.Tomorrow -> R.plurals.notice_photos_tomorrow
    }
    return resources.getQuantityString(words, notice.count, notice.count)
}

private fun Context.save(notice: Notice.Photos) =
    resources.getQuantityString(R.plurals.notice_photos_save, notice.count)

private fun Context.people(names: List<String>): String {
    if (names.size == 1) return names.single()
    if (names.size > MOST_NAMES) {
        val first = names.take(MOST_NAMES - 1)
        return getString(R.string.notice_more_people, first.joinToString(", "), names.size - first.size)
    }
    return getString(R.string.notice_people, names.dropLast(1).joinToString(", "), names.last())
}
