package com.trektalk.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import androidx.room.Room
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.data.TrekDao
import com.trektalk.app.data.TrekDatabase
import com.trektalk.app.squad.KeystoreSecretBox
import com.trektalk.app.map.OfflineMaps
import com.trektalk.app.sos.SosCenter
import com.trektalk.app.sos.SosRinger
import com.trektalk.app.squad.SquadListeners
import com.trektalk.app.squad.SquadMap
import com.trektalk.app.squad.SquadRepository
import com.trektalk.app.squad.SquadStore
import com.trektalk.app.squad.SupabaseTransport
import com.trektalk.app.tracking.TrackingService
import com.trektalk.app.tracking.toPoint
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
import kotlinx.coroutines.launch

open class TrekTalkApplication : Application() {
    private val database by lazy { Room.databaseBuilder(this, TrekDatabase::class.java, "treks.db").build() }
    private val store by lazy { SquadStore(this, KeystoreSecretBox()) }
    private val visibleActivities = MutableStateFlow(0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val trekDao: TrekDao by lazy { database.trekDao() }

    val voice: Voice by lazy {
        Voice(PhoneMicrophone(this), PhoneLoudspeaker(this), database, store, { squads }, scope, Dispatchers.IO)
    }

    val squadMap: SquadMap by lazy { SquadMap(database, { squads }, scope, ::batteryPercent) }

    /** Sets up the map library. Use from the main thread. */
    val offlineMaps: OfflineMaps by lazy { OfflineMaps(this) }

    val sos: SosCenter by lazy {
        SosCenter(database, { squads }, store::senderId, scope, Dispatchers.IO, ::lastPosition, ::batteryPercent)
    }

    /** For the SOS screen. It never leaves this phone. */
    var emergencyNumber: String
        get() = store.emergencyNumber
        set(value) { store.emergencyNumber = value }

    /** Null if this build has no Supabase project. */
    var squads: SquadRepository? = null
        private set

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(VisibleActivityCounter())
        val ringer = SosRinger(this)
        scope.launch { sos.alarm.collect(ringer::ring) }
        scope.launch { sos.alerts.collect(ringer::show) }
        if (BuildConfig.SUPABASE_URL.isEmpty() || BuildConfig.SUPABASE_PUBLISHABLE_KEY.isEmpty()) return
        val supabase = SupabaseTransport(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
        squads = SquadRepository(
            server = supabase,
            transport = supabase,
            database = database,
            store = store,
            scope = scope,
            active = shouldConnect(),
            listener = SquadListeners(voice, squadMap, sos),
            io = Dispatchers.IO,
            batteryPercent = ::batteryPercent,
        )
    }

    /** The phone is connected while the app is on screen, a trek is being recorded, or its own SOS is active. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun shouldConnect(): Flow<Boolean> {
        val onScreen = visibleActivities.transformLatest { count ->
            // Turning the phone or briefly opening another app should not cause a reconnect.
            if (count == 0) delay(5_000)
            emit(count > 0)
        }
        return combine(onScreen, TrackingService.running, sos.own) { visible, recording, own ->
            visible || recording || own != null
        }
    }

    private fun batteryPercent(): Int? = getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }

    /** The newest place this phone knows. Prefers GPS, which is far more exact. Blocks. */
    @SuppressLint("MissingPermission")
    fun lastPosition(): TrackPoint? {
        val saved = trekDao.newestPoint()
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return saved
        val manager = getSystemService(LocationManager::class.java)
        val known = manager.allProviders.associateWith { manager.getLastKnownLocation(it)?.toPoint(0) }
        val gps = listOfNotNull(saved, known[LocationManager.GPS_PROVIDER]).maxByOrNull { it.time }
        val other = known.values.filterNotNull().maxByOrNull { it.time }
        return if (gps != null && (other == null || other.time - gps.time < 120_000)) gps else other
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
