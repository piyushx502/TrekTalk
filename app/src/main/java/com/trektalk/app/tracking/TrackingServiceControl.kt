package com.trektalk.app.tracking

import android.content.Context
import android.content.Intent
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.domain.trek.TrackingMode

/** Records through [TrackingService], which goes on while the screen is off. */
class TrackingServiceControl(private val context: Context) : TrackingControl {
    override fun start(mode: TrackingMode) {
        context.startForegroundService(
            Intent(context, TrackingService::class.java).putExtra(TrackingService.EXTRA_MODE, mode.name),
        )
    }

    override fun finish() {
        try {
            context.startService(Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_FINISH))
        } catch (_: IllegalStateException) {
            // Android forbids starting a service from the background when it is not running anyway.
        }
    }
}
