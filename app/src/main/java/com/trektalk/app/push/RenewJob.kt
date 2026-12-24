package com.trektalk.app.push

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.trektalk.shared.data.push.PushAddress
import com.trektalk.shared.data.push.RENEW_SECONDS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** Renews the address about once a week if nobody opens the app. Whether it is due, [PushAddress] decides. */
class RenewJob : JobService() {
    private val address: PushAddress by inject()
    private val scope: CoroutineScope by inject()
    private var waiting: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        address.look()
        waiting = scope.launch {
            delay(TIME_MILLIS)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        waiting?.cancel()
        return false
    }

    companion object {
        private const val JOB_ID = 1

        /** Enough for Google and our server. */
        private const val TIME_MILLIS = 45_000L

        fun plan(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, RenewJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(RENEW_SECONDS * 1000).build(),
            )
        }
    }
}
