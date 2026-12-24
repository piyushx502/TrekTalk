package com.trektalk.app.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.BatteryManager
import com.trektalk.app.tracking.toPoint
import com.trektalk.shared.data.phone.KnownPlaces
import com.trektalk.shared.data.phone.PhoneStatus

class AndroidPhoneStatus(private val context: Context) : PhoneStatus {
    override fun batteryPercent(): Int? = context.getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }

    @SuppressLint("MissingPermission")
    override fun knownPlaces(): KnownPlaces {
        val permission = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        if (permission != PackageManager.PERMISSION_GRANTED) return KnownPlaces(gps = null, other = null)
        val manager = context.getSystemService(LocationManager::class.java)
        val known = manager.allProviders.associateWith {
            runCatching { manager.getLastKnownLocation(it)?.toPoint(0) }.getOrNull()
        }
        return KnownPlaces(
            gps = known[LocationManager.GPS_PROVIDER],
            other = (known - LocationManager.GPS_PROVIDER).values.filterNotNull().maxByOrNull {
                it.time
            },
        )
    }
}
