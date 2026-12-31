package com.trektalk.app.push

import android.app.PendingIntent
import android.content.*
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.squad.SquadTreks
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

private const val ACTION_NOT_NOW = "com.trektalk.app.NOT_NOW"
private const val EXTRA_ROOM = "room"

/** The button Not now in the question whether to come on a trek. It answers without opening the app. */
class TrekAnswerReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        val roomId = intent.getStringExtra(EXTRA_ROOM)
        if (intent.action != ACTION_NOT_NOW || roomId == null) return
        get<NoticeBoard>().remove(Notice.TREK + roomId)
        val treks = get<SquadTreks>()
        // What is not sent in this time goes out when the phone is connected again.
        keepAlive(get()) {
            treks.notComing(roomId)
            treks.untilSent()
        }
    }

    companion object {
        fun notNow(context: Context, roomId: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, TrekAnswerReceiver::class.java).setAction(ACTION_NOT_NOW).setIdentifier(roomId)
                .putExtra(EXTRA_ROOM, roomId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
