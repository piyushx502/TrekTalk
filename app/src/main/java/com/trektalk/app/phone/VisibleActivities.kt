package com.trektalk.app.phone

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.trektalk.shared.data.phone.AppVisibility
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Calls [onLeave] at once when the app is no longer on screen. That is also so for a moment when Android builds the
 * screen again, for example because the phone is turned. Then it gets true, because nobody has left.
 */
class VisibleActivities(
    private val onLeave: (isRebuilt: Boolean) -> Unit,
) : AppVisibility, Application.ActivityLifecycleCallbacks {
    private val count = MutableStateFlow(0)
    override val isVisible: Flow<Boolean> = count.map { it > 0 }.distinctUntilChanged()

    override fun onActivityStarted(activity: Activity) {
        count.value++
    }

    override fun onActivityStopped(activity: Activity) {
        if (--count.value == 0) onLeave(activity.isChangingConfigurations)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
