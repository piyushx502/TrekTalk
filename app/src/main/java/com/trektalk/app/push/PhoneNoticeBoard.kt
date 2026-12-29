package com.trektalk.app.push

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.util.Log
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
import com.trektalk.shared.data.push.Manner
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.NoticeBoard

/**
 * Android's list of notifications. While the alarm of a closed app rings, Android wants the service that plays it to
 * have a notification. So the service borrows one of those about the SOS. Call from the main thread.
 */
class PhoneNoticeBoard(private val context: Context) : NoticeBoard {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** What was shown last under each tag, to give it back when the service ends. */
    private val known = mutableMapOf<String, Notice>()

    /** The one that the service has borrowed. */
    private var borrowed: Notice? = null

    init {
        createChannels()
    }

    private fun createChannels() {
        // The app's siren already plays. This one existed before, and Android does not let anybody change it.
        val sos = NotificationChannel(SOS, context.getString(R.string.sos_channel), NotificationManager.IMPORTANCE_HIGH)
        sos.setSound(null, null)
        val alarm = NotificationChannel(
            SOS_ALARM, context.getString(R.string.sos_alarm_channel), NotificationManager.IMPORTANCE_HIGH,
        )
        // By its name, because numbers change with each version and Android keeps this for ever.
        val sound = Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(context.packageName)
            .appendPath("raw").appendPath(context.resources.getResourceEntryName(R.raw.sos_alarm)).build()
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        alarm.setSound(sound, attributes)
        alarm.enableVibration(true)
        alarm.vibrationPattern = LongArray(30) { if (it % 2 == 0) 400 else 800 }
        val messages = NotificationChannel(
            MESSAGES, context.getString(R.string.messages_channel), NotificationManager.IMPORTANCE_HIGH,
        )
        val requests = NotificationChannel(
            REQUESTS, context.getString(R.string.requests_channel), NotificationManager.IMPORTANCE_HIGH,
        )
        // Of its own, so that whoever does not want it need not switch off the messages. It can wait, so it does not
        // appear on top of what the user is doing.
        val photos = NotificationChannel(
            PHOTOS, context.getString(R.string.photos_channel), NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannels(listOf(sos, alarm, messages, requests, photos))
    }

    fun isAllowed(): Boolean = manager.areNotificationsEnabled()

    fun isSosOn(): Boolean = isAllowed() && listOf(SOS, SOS_ALARM).none {
        manager.getNotificationChannel(it)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** The user can switch off this kind alone. */
    fun isPhotosOn(): Boolean = isAllowed() &&
        manager.getNotificationChannel(PHOTOS)?.importance != NotificationManager.IMPORTANCE_NONE

    override fun shown(): Set<String> {
        val tags = attempt { manager.activeNotifications.filter { it.id == NOTICE_ID }.mapNotNull { it.tag }.toSet() }
        return tags.orEmpty() + setOfNotNull(borrowed?.tag)
    }

    override fun show(notice: Notice, manner: Manner) {
        known[notice.tag] = notice
        if (notice.tag == borrowed?.tag) {
            borrowed = notice
            attempt { manager.notify(SERVICE_ID, build(notice, manner)) }
        } else {
            attempt { manager.notify(notice.tag, NOTICE_ID, build(notice, manner)) }
        }
    }

    override fun remove(tag: String) {
        known -= tag
        attempt { manager.cancel(tag, NOTICE_ID) }
        if (tag != borrowed?.tag) return
        // The service still needs one: the name in place of the general text.
        val next = known.values.firstOrNull { it.isAlarm }
        // Without one, a later alarm must not get the name of this person.
        borrowed = next
        if (next == null) return
        attempt { manager.notify(SERVICE_ID, build(next, Manner.Quiet)) }
        attempt { manager.cancel(next.tag, NOTICE_ID) }
    }

    /** For the service. If nothing about an SOS is shown yet, it is [first]. */
    fun lend(first: Notice): Notification {
        val notice = borrowed ?: known.values.firstOrNull { it.isAlarm } ?: first
        borrowed = notice
        return build(notice, Manner.Normal)
    }

    /** After the service has its notification, the same one must not be there twice. */
    fun lent() {
        borrowed?.let { attempt { manager.cancel(it.tag, NOTICE_ID) } }
    }

    /** The service has ended and its notification is gone. */
    fun giveBack() {
        val notice = borrowed ?: return
        borrowed = null
        known[notice.tag]?.let { attempt { manager.notify(it.tag, NOTICE_ID, build(it, Manner.Quiet)) } }
    }

    private val Notice.isAlarm get() = this is Notice.NeedsHelp || this == Notice.General.Sos || this == Notice.Test

    fun build(notice: Notice, manner: Manner): Notification {
        val channel = channelOf(notice, manner)
        val open = PendingIntent.getActivity(
            context, REQUEST_CODE_OPEN, notice.intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, withoutSplashIcon(),
        )
        val builder = builder(channel, context.wordsOf(notice)).setContentIntent(open)
        when (notice) {
            is Notice.NeedsHelp, Notice.General.Sos -> builder.setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
            Notice.Test -> builder.setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true)
            is Notice.Messages, Notice.General.Message ->
                builder.setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true)
            is Notice.Photos -> {
                val save = Notification.Action.Builder(null, context.getString(R.string.notice_save_photos), open)
                builder.setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).addAction(save.build())
            }
            is Notice.TrekStarts -> {
                builder.setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true)
                if (notice.isAsked) {
                    val join = PendingIntent.getActivity(
                        context, REQUEST_CODE_OPEN, joinTrekIntent(context, notice.roomId),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, withoutSplashIcon(),
                    )
                    val no = TrekAnswerReceiver.notNow(context, notice.roomId)
                    builder.addAction(action(DesignR.string.trek_not_now, no))
                    builder.addAction(action(DesignR.string.trek_join, join))
                }
            }
            else -> builder.setAutoCancel(true)
        }
        val public = context.publicWordsOf(notice)
        builder.setVisibility(if (public == null) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
        if (public != null) builder.setPublicVersion(builder(channel, public).build())
        if (manner == Manner.Quiet) {
            // Android has no word for it. In a group that only its summary may announce, this one says nothing.
            builder.setGroup(notice.tag).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
        }
        return builder.build()
    }

    private fun builder(channel: String, words: NoticeWords) = Notification.Builder(context, channel)
        .setSmallIcon(DesignR.drawable.ic_squad)
        .setContentTitle(words.title)
        .setContentText(words.text)

    private fun action(words: Int, intent: PendingIntent) =
        Notification.Action.Builder(null, context.getString(words), intent).build()

    private fun channelOf(notice: Notice, manner: Manner) = when (notice) {
        is Notice.Messages, Notice.General.Message, is Notice.TrekStarts, Notice.General.Trek -> MESSAGES
        is Notice.WantsToJoin, Notice.General.Request -> REQUESTS
        is Notice.Photos -> PHOTOS
        else -> if (manner == Manner.Alarm) SOS_ALARM else SOS
    }

    private fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: RuntimeException) {
        Log.w("NoticeBoard", "A notification failed: ${e::class.simpleName}")
        null
    }

    companion object {
        const val SOS = "sos"
        const val SOS_ALARM = "sos_alarm"
        const val MESSAGES = "messages"
        const val REQUESTS = "requests"
        const val PHOTOS = "photos"

        /** Up to version 0.8.0 this was the number of every SOS notification. */
        const val NOTICE_ID = 3
        const val SERVICE_ID = 4
        private const val REQUEST_CODE_OPEN = 3
    }
}
