package com.trektalk.app.phone

import android.app.Activity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class VisibleActivitiesTest {
    @Test
    fun `leaving is noticed at once, but only when nothing of the app is on screen`() = runBlocking {
        var left = 0
        val visible = VisibleActivities(onLeave = { left++ })
        assertEquals(false, visible.isVisible.first())
        visible.onActivityStarted(Activity())
        visible.onActivityStarted(Activity())
        visible.onActivityStopped(Activity())
        assertEquals(0, left)
        assertEquals(true, visible.isVisible.first())
        visible.onActivityStopped(Activity())
        assertEquals(1, left)
        assertEquals(false, visible.isVisible.first())
    }

    @Test
    fun `turning the phone is not the same as leaving`() {
        val rebuilt = mutableListOf<Boolean>()
        val visible = VisibleActivities(onLeave = { rebuilt += it })
        val turned = object : Activity() {
            override fun isChangingConfigurations() = true
        }
        visible.onActivityStarted(turned)
        visible.onActivityStopped(turned)
        assertEquals(listOf(true), rebuilt)
        val next = Activity()
        visible.onActivityStarted(next)
        visible.onActivityStopped(next)
        assertEquals(listOf(true, false), rebuilt)
    }
}
