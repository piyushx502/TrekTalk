package com.trektalk.app

import android.app.Activity
import android.app.Application
import android.os.BatteryManager
import android.os.Bundle
import androidx.room.Room
import com.trektalk.app.data.TrekDao
import com.trektalk.app.data.TrekDatabase
import com.trektalk.app.squad.KeystoreSecretBox
import com.trektalk.app.squad.SquadRepository
import com.trektalk.app.squad.SquadStore
import com.trektalk.app.squad.SupabaseTransport
import com.trektalk.app.tracking.TrackingService
import com.trektalk.app.voice.PhoneLoudspeaker
import com.trektalk.app.voice.PhoneMicrophone
import com.trektalk.app.voice.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.transformLatest

class TrekTalkApplication : Application() {
    private val database by lazy { Room.databaseBuilder(this, TrekDatabase::class.java, "treks.db").build() }
    private val store by lazy { SquadStore(this, KeystoreSecretBox()) }
    private val visibleActivities = MutableStateFlow(0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val trekDao: TrekDao by lazy { database.trekDao() }

    val voice: Voice by lazy {
        Voice(PhoneMicrophone(this), PhoneLoudspeaker(this), database, store, { squads }, scope, Dispatchers.IO)
    }

    /** Null if this build has no Supabase project. */
    var squads: SquadRepository? = null
        private set

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(VisibleActivityCounter())
        if (BuildConfig.SUPABASE_URL.isEmpty() || BuildConfig.SUPABASE_PUBLISHABLE_KEY.isEmpty()) return
        val supabase = SupabaseTransport(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
        squads = SquadRepository(
            server = supabase,
            transport = supabase,
            database = database,
            store = store,
            scope = scope,
            active = shouldConnect(),
            listener = voice,
            io = Dispatchers.IO,
            batteryPercent = {
                getSystemService(BatteryManager::class.java)
                    .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
            },
        )
    }

    /** The phone is connected while the app is on screen or a trek is being recorded. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun shouldConnect(): Flow<Boolean> {
        val onScreen = visibleActivities.transformLatest { count ->
            // Turning the phone or briefly opening another app should not cause a reconnect.
            if (count == 0) delay(5_000)
            emit(count > 0)
        }
        return combine(onScreen, TrackingService.running) { visible, recording -> visible || recording }
    }

    private inner class VisibleActivityCounter : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) { visibleActivities.value++ }
        override fun onActivityStopped(activity: Activity) {
            // The microphone is used only while the app is on screen.
            if (--visibleActivities.value == 0) voice.stopTalking()
        }
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
