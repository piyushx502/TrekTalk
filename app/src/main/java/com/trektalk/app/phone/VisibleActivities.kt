package com.trektalk.app.phone

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.trektalk.shared.data.phone.AppVisibility
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Calls [onLeave] at once when the app is no longer on screen. */
class VisibleActivities(private val onLeave: () -> Unit) : AppVisibility, Application.ActivityLifecycleCallbacks {
    private val count = MutableStateFlow(0)
    override val isVisible: Flow<Boolean> = count.map { it > 0 }.distinctUntilChanged()

    override fun onActivityStarted(activity: Activity) {
        count.value++
    }

    override fun onActivityStopped(activity: Activity) {
        if (--count.value == 0) onLeave()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
