package com.trektalk.app

import android.app.Application
import com.trektalk.app.di.appModule
import com.trektalk.app.phone.VisibleActivities
import com.trektalk.app.push.RenewJob
import com.trektalk.shared.data.push.PhotoWarnings
import com.trektalk.shared.data.push.PushAddress
import com.trektalk.shared.data.push.PushSignals
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.di.SharedConfig
import com.trektalk.shared.di.androidSharedModule
import com.trektalk.shared.di.sharedModule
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
        // The squads connect by themselves, so they must exist even before a screen asks for them.
        if (config.hasServer) koin.get<SquadRepository>()
        // Rings and shows notifications, also if a signal from Google has started the closed app.
        koin.get<PushSignals>()
        koin.get<PushAddress>()
        if (config.hasServer) {
            RenewJob.plan(this)
            koin.get<PhotoWarnings>()
        }
    }
}
