package com.trektalk.app

import android.content.Context
import java.util.concurrent.CompletableFuture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Android starts this helper of the Supabase library before the app. The test environment does not. */
class StartedByTest : TrekTalkApplication() {
    override fun onCreate() {
        val helper = Class.forName("com.russhwolf.settings.SettingsInitializer")
        helper.getMethod("create", Context::class.java)
            .invoke(helper.getDeclaredConstructor().newInstance(), this)
        super.onCreate()
    }
}

/** The other tests replace the application class, so only this one notices when the real one cannot start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = StartedByTest::class)
class AppStartTest {
    @Test
    fun `the app starts and its parts are connected`() {
        val app = RuntimeEnvironment.getApplication() as TrekTalkApplication
        shadowOf(app.mainLooper).idle()
        assertNull(app.sos.own.value)
        assertNull(CompletableFuture.supplyAsync { app.lastPosition() }.get())
        assertNull(app.voice.status.value)
        app.emergencyNumber = "123"
        assertEquals("123", app.emergencyNumber)
    }
}
