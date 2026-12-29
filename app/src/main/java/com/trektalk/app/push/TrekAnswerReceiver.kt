package com.trektalk.app.push

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.squad.SquadTreks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

private const val ACTION_NOT_NOW = "com.trektalk.app.NOT_NOW"
private const val EXTRA_ROOM = "room"

/** Android stops an app that takes longer. What is not sent by then goes out when the phone is connected again. */
private const val MOST_MILLIS = 8_000L

/** The button Not now in the question whether to come on a trek. It answers without opening the app. */
class TrekAnswerReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        val roomId = intent.getStringExtra(EXTRA_ROOM)
        if (intent.action != ACTION_NOT_NOW || roomId == null) return
        get<NoticeBoard>().remove(Notice.TREK + roomId)
        val treks = get<SquadTreks>()
        val pending = goAsync()
        get<CoroutineScope>().launch {
            try {
                withTimeoutOrNull(MOST_MILLIS) {
                    treks.notComing(roomId)
                    treks.untilSent()
                }
            } finally {
                pending?.finish()
            }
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
