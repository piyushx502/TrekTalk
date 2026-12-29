package com.trektalk.app.push

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import com.trektalk.shared.data.push.Manner
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.Notice.Messages.Kind
import com.trektalk.shared.data.push.Notice.Photos.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private val help = Notice.NeedsHelp("k", "r", "Ravi", "Family")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class PhoneNoticeBoardTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val board = PhoneNoticeBoard(app)

    private fun texts(notification: Notification) = listOfNotNull(
        notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
    )

    private fun build(notice: Notice, manner: Manner = Manner.Normal) = board.build(notice, manner)
    private fun messages(count: Int, vararg names: String?, kind: Kind = Kind.Any) =
        Notice.Messages("r", "Family", count, names.toList(), kind)

    private fun photos(count: Int, until: Until = Until.Tomorrow) = Notice.Photos("r", "Family", count, until)

    private fun trek(isAsked: Boolean) = Notice.TrekStarts("r", "Family", "Ravi", isAsked)

    @Test
    fun `every notification says exactly what the spec says`() {
        val expected = mapOf(
            help to listOf("Ravi needs help", "Family · tap to see where"),
            Notice.NeedsHelp("k", "r", null, null) to listOf("Someone needs help", "Tap to see where"),
            Notice.OldSos("k", "r", "Ravi", "Family") to listOf("Old SOS from Ravi", "Family · tap to see where"),
            Notice.SosOver("k", "r", "Ravi") to listOf("Ravi is safe. The SOS is over"),
            Notice.SosSeen("k", "Ravi") to listOf("Ravi has seen your SOS"),
            messages(1, "Ravi") to listOf("Family", "New message from Ravi"),
            messages(1, "Ravi", kind = Kind.Voice) to listOf("Family", "Voice message from Ravi"),
            messages(1, "Ravi", kind = Kind.Photo) to listOf("Family", "Photo from Ravi"),
            messages(1, "Ravi", kind = Kind.Place) to listOf("Family", "Place from Ravi"),
            messages(2, "Ravi", kind = Kind.Photo) to listOf("Family", "2 new messages from Ravi"),
            photos(4) to listOf("Family", "4 photos are deleted tomorrow. Tap to save them."),
            photos(1) to listOf("Family", "1 photo is deleted tomorrow. Tap to save it."),
            photos(4, Until.ByTomorrow) to listOf("Family", "4 photos are deleted by tomorrow. Tap to save them."),
            photos(4, Until.Today) to listOf("Family", "4 photos are deleted today. Tap to save them."),
            photos(1, Until.Today) to listOf("Family", "1 photo is deleted today. Tap to save it."),
            messages(5, "Ravi", "Meera") to listOf("Family", "5 new messages from Ravi and Meera"),
            messages(9, "Ravi", "Meera", "Asha", "Tom") to
                listOf("Family", "9 new messages from Ravi, Meera and 2 others"),
            Notice.WantsToJoin("r", "q", "Meera", "Family") to listOf("Family", "Meera wants to join"),
            trek(isAsked = true) to listOf("Ravi starts a trek with Family", "Are you coming?"),
            trek(isAsked = false) to listOf("Family", "Ravi started a trek"),
            Notice.General.Trek to listOf("A trek starts in one of your squads"),
            Notice.General.Sos to listOf("SOS in one of your squads.", "Open TrekTalk now."),
            Notice.General.Message to listOf("New message in one of your squads"),
            Notice.General.Request to listOf("Somebody wants to join one of your squads"),
            Notice.General.OwnSosNews to listOf("There is news about your SOS.", "Open TrekTalk."),
            Notice.General.SosNews to listOf("There is news about an SOS.", "Open TrekTalk."),
            Notice.Test to listOf("TEST", "Only a test alarm. Nobody needs help."),
        )
        assertEquals(expected.values.toList(), expected.keys.map { texts(build(it)) })
    }

    @Test
    fun `a locked phone hides who wrote, but never an SOS`() {
        assertEquals(listOf("4 photos are deleted tomorrow."), texts(build(photos(4)).publicVersion))
        val private = listOf(
            messages(1, "Ravi"), Notice.WantsToJoin("r", "q", "Meera", "Family"), photos(4), trek(true),
        )
        for (notice in private) {
            assertEquals(Notification.VISIBILITY_PRIVATE, build(notice).visibility)
        }
        assertEquals(listOf("New message"), texts(build(messages(5, "Ravi")).publicVersion))
        assertEquals(
            listOf("Somebody wants to join one of your squads"),
            texts(build(Notice.WantsToJoin("r", "q", "Meera", "Family")).publicVersion),
        )
        for (notice in listOf(help, Notice.General.Sos, Notice.SosOver("k", "r", "Ravi"))) {
            assertEquals(Notification.VISIBILITY_PUBLIC, build(notice).visibility)
            assertNull(build(notice).publicVersion)
        }
    }

    @Test
    fun `messages can be silenced without the SOS, and Android can play the alarm itself`() {
        assertEquals("sos", build(help).channelId)
        assertEquals("sos_alarm", build(help, Manner.Alarm).channelId)
        assertEquals("messages", build(messages(1, "Ravi")).channelId)
        assertEquals("requests", build(Notice.General.Request).channelId)
        assertNull(manager.getNotificationChannel("sos").sound)
        val alarm = manager.getNotificationChannel("sos_alarm")
        assertEquals(AudioAttributes.USAGE_ALARM, alarm.audioAttributes.usage)
        assertEquals("android.resource://${app.packageName}/raw/sos_alarm", alarm.sound.toString())
        assertTrue(alarm.shouldVibrate())
        assertEquals(Notification.GROUP_ALERT_SUMMARY, build(messages(1, "Ravi"), Manner.Quiet).groupAlertBehavior)
    }

    @Test
    fun `photos have a button to save them, and a kind of their own that can be silenced`() {
        val notification = build(photos(4))
        assertEquals("photos", notification.channelId)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, manager.getNotificationChannel("photos").importance)
        val action = notification.actions.single()
        assertEquals("Save photos", action.title)
        assertEquals(notification.contentIntent, action.actionIntent)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, build(photos(4), Manner.Quiet).groupAlertBehavior)
    }

    @Test
    fun `only who is asked gets the two buttons, and Join only opens the question`() {
        val asked = build(trek(isAsked = true))
        assertEquals("messages", asked.channelId)
        assertEquals("messages", build(Notice.General.Trek).channelId)
        assertEquals(listOf("Not now", "Join"), asked.actions.map { it.title.toString() })
        val (no, join) = asked.actions.map { shadowOf(it.actionIntent) }
        assertTrue(no.isBroadcastIntent)
        assertTrue(join.isActivityIntent)
        assertEquals(Tap.JoinTrek("r"), tapOf(join.savedIntent))
        assertNull(build(trek(isAsked = false)).actions)
        assertEquals(listOf("A trek starts in one of your squads"), texts(asked.publicVersion))
    }

    @Test
    fun `a switched off kind is noticed`() {
        assertTrue(board.isSosOn())
        val messages = manager.getNotificationChannel("messages")
        messages.importance = NotificationManager.IMPORTANCE_NONE
        manager.createNotificationChannel(messages)
        assertTrue(board.isSosOn())
        shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(board.isAllowed())
        assertFalse(board.isSosOn())
        assertFalse(board.isPhotosOn())
    }

    @Test
    fun `the notice about photos can be switched off alone`() {
        assertTrue(board.isPhotosOn())
        val photos = manager.getNotificationChannel("photos")
        photos.importance = NotificationManager.IMPORTANCE_NONE
        manager.createNotificationChannel(photos)
        assertFalse(board.isPhotosOn())
        assertTrue(board.isAllowed())
    }

    @Test
    fun `the alarm service borrows a notification and gives it back`() {
        board.show(Notice.General.Sos, Manner.Normal)
        board.lend(Notice.General.Sos)
        board.lent()
        assertNull(shadowOf(manager).getNotification(Notice.General.Sos.tag, PhoneNoticeBoard.NOTICE_ID))
        assertTrue(Notice.General.Sos.tag in board.shown())
        // The name takes the place of the general text.
        board.show(help, Manner.Quiet)
        board.remove(Notice.General.Sos.tag)
        assertEquals(setOf(help.tag), board.shown())
        val service = shadowOf(manager).getNotification(PhoneNoticeBoard.SERVICE_ID)
        assertEquals("Ravi needs help", texts(service).first())
        board.giveBack()
        assertEquals(setOf(help.tag), board.shown())
        assertEquals(
            "Ravi needs help",
            texts(shadowOf(manager).getNotification(help.tag, PhoneNoticeBoard.NOTICE_ID)).first(),
        )
        board.remove(help.tag)
        assertEquals(emptySet<String>(), board.shown())
    }

    @Test
    fun `a later alarm never gets the name of an earlier one`() {
        board.show(help, Manner.Normal)
        board.lend(Notice.General.Sos)
        board.lent()
        board.remove(help.tag)
        assertEquals(emptySet<String>(), board.shown())
        board.show(Notice.NeedsHelp("m", "r", "Meera", "Family"), Manner.Normal)
        assertEquals("Meera needs help", texts(board.lend(Notice.General.Sos)).first())
    }

    @Test
    fun `a tap opens the right page, but not again from the list of recent apps`() {
        val expected = mapOf(
            help to Tap.Alert("k"),
            Notice.OldSos("o", "r", "Ravi", null) to Tap.Alert("o"),
            Notice.SosOver("k", "r", "Ravi") to Tap.Alert("k"),
            Notice.SosSeen("k", "Ravi") to Tap.OwnSos,
            Notice.General.OwnSosNews to Tap.OwnSos,
            messages(1, "Ravi") to Tap.Chat("r"),
            Notice.WantsToJoin("r", "q", "Meera", "Family") to Tap.Details("r"),
            photos(4) to Tap.Photos("r"),
            trek(true) to Tap.Chat("r"),
            Notice.General.Trek to Tap.Squads,
            Notice.General.Message to Tap.Squads,
            Notice.General.Request to Tap.Squads,
            Notice.Test to Tap.TestAlarm,
            Notice.General.Sos to null,
            Notice.General.SosNews to null,
        )
        assertEquals(expected.values.toList(), expected.keys.map { tapOf(it.intent(app)) })
        val old = help.intent(app).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(tapOf(old))
        assertNull(tapOf(Intent(Intent.ACTION_MAIN)))
        // Otherwise one would open what the other is about.
        assertFalse(help.intent(app).filterEquals(messages(1, "Ravi").intent(app)))
    }
}
