package com.trektalk.app

import android.app.Application
import com.trektalk.app.di.appModule
import com.trektalk.app.phone.VisibleActivities
import com.trektalk.app.sos.SosRinger
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.di.SharedConfig
import com.trektalk.shared.di.androidSharedModule
import com.trektalk.shared.di.sharedModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

open class TrekTalkApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val config = SharedConfig(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
        val koin = startKoin {
            androidContext(this@TrekTalkApplication)
            modules(sharedModule(config), androidSharedModule, appModule)
        }.koin
        registerActivityLifecycleCallbacks(koin.get<VisibleActivities>())
        val scope = koin.get<CoroutineScope>()
        val sos = koin.get<SosCenter>()
        val ringer = SosRinger(this)
        scope.launch { sos.alarm.collect(ringer::ring) }
        scope.launch { sos.alerts.collect(ringer::show) }
        // The squads connect by themselves, so they must exist even before a screen asks for them.
        if (config.hasServer) koin.get<SquadRepository>()
    }
}
