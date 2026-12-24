package com.trektalk.app.push

import android.app.Service
import android.content.Context
import android.content.Intent
import android.util.Log
import com.trektalk.app.sos.SosRinger
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.Siren

/** Plays the alarm, and lets a short service keep the closed app running meanwhile. Call from the main thread. */
class PhoneSiren(private val context: Context, private val board: PhoneNoticeBoard) : Siren {
    private val ringer = SosRinger(context)
    private var first: Notice = Notice.General.Sos
    private var service: Service? = null
    private var isWanted = false
    private var isRinging = false

    /** Only changes count, because ending the alarm also ends every other vibration of the app. */
    override fun ring(on: Boolean) {
        if (on == isRinging) return
        isRinging = on
        ringer.ring(on)
    }

    override fun hold(first: Notice): Boolean {
        this.first = first
        isWanted = try {
            context.startForegroundService(Intent(context, AlarmService::class.java))
            true
        } catch (e: RuntimeException) {
            // Google gave the signal a lower priority, or it came too long ago.
            Log.w("PhoneSiren", "Android does not let the alarm service start: ${e::class.simpleName}")
            false
        }
        return isWanted
    }

    /** Android stops an app that ends such a service before it has shown its notification. Then [started] ends it. */
    override fun letGo() {
        isWanted = false
        service?.let(::end)
    }

    internal fun started(service: AlarmService) {
        val isShown = try {
            service.show(board.lend(first))
            true
        } catch (e: RuntimeException) {
            Log.w("PhoneSiren", "The alarm service could not start: ${e::class.simpleName}")
            false
        }
        this.service = service
        if (isShown) board.lent()
        if (!isWanted || !isShown) end(service)
    }

    /** Android ended it. */
    internal fun ended(service: Service) {
        if (this.service !== service) return
        this.service = null
        board.giveBack()
    }

    private fun end(service: Service) {
        this.service = null
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        service.stopSelf()
        board.giveBack()
    }
}
