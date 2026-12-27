package com.trektalk.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.telephony.SmsManager
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import com.trektalk.app.di.appModule
import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.push.PendingTap
import com.trektalk.app.push.Tap
import com.trektalk.app.push.intent
import com.trektalk.app.sos.TextResultReceiver
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.data.voice.Voice
import com.trektalk.shared.di.SharedConfig
import com.trektalk.shared.di.androidSharedModule
import com.trektalk.shared.di.sharedModule
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.expectedBytes
import com.trektalk.shared.presentation.chat.ChatListViewModel
import com.trektalk.shared.presentation.chat.ChatViewModel
import com.trektalk.shared.presentation.history.HistoryViewModel
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.profile.ProfileViewModel
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.shared.storage.LocalSettings
import java.util.concurrent.CompletableFuture
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.robolectric.Robolectric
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

/**
 * Ends the app after a test, also what it still does in the background. That would otherwise fail without Android, in
 * the middle of another test.
 */
fun stopApp() {
    val work = GlobalContext.get().get<CoroutineScope>().coroutineContext.job
    work.cancel()
    val end = System.nanoTime() + 10_000_000_000
    while (!work.isCompleted) {
        check(System.nanoTime() < end) { "The app still works in the background" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
    stopKoin()
}

/** The real map needs code that runs only on a phone. */
private object NoOfflineMaps : OfflineMaps {
    override val areas = MutableStateFlow<List<Area>?>(emptyList())
    override suspend fun expectedBytes(bounds: Bounds) = 0L
    override fun isOnMobileData() = false
    override suspend fun freeBytes() = 0L
    override fun download(name: String, bounds: Bounds, onError: () -> Unit) = Unit
    override fun resume(id: Long) = Unit
    override fun delete(id: Long) = Unit
}

/** Starts the real application class, so this test notices when it cannot start or when a part is missing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = StartedByTest::class)
class AppStartTest {
    @After
    fun stop() = stopApp()

    @Test
    fun `the app starts and its parts are connected`() {
        shadowOf(RuntimeEnvironment.getApplication().mainLooper).idle()
        val koin = GlobalContext.get()
        assertNull(koin.get<SosCenter>().own.value)
        assertNull(
            CompletableFuture.supplyAsync {
                koin.get<TrekRepository>().lastPosition()
            }.get(),
        )
        assertNull(koin.get<Voice>().status.value)
        koin.get<SquadStore>().emergencyNumber = "123"
        assertEquals("123", koin.get<SquadStore>().emergencyNumber)
    }

    /** Android starts the app with the result of a text if it was closed meanwhile. */
    @Test
    fun `the result of a text is saved, whoever started the app`() {
        val settings = GlobalContext.get().get<LocalSettings>()
        val handed = """{"sosId":7,"number":"123","steps":{"Help":{"state":"handed","at":1,"attempt":1}},"endedAt":1}"""
        settings.setText("sosTexts", handed, safely = true)
        val app = RuntimeEnvironment.getApplication()
        val result = Intent(app, TextResultReceiver::class.java)
        app.sendOrderedBroadcast(
            result.setData("trektalk-text://result/7/Help/1/0/1".toUri()), null, null, null,
            SmsManager.RESULT_ERROR_NO_SERVICE, null, null,
        )
        fun state() = settings.text("sosTexts").orEmpty()
        repeat(100) {
            shadowOf(app.mainLooper).idle()
            if ("handed" in state()) Thread.sleep(20)
        }
        assertFalse(state(), "handed" in state())
    }

    private val MainActivity.waitingTap get() = ViewModelProvider(this)[PendingTap::class.java]

    /** The next activity, as Android makes it after the phone was turned. It is not shown, because of the real map. */
    private fun MainActivity.turned(): MainActivity {
        val kept = Activity::class.java.getDeclaredMethod("retainNonConfigurationInstances")
            .apply { isAccessible = true }.invoke(this)
        val next = Robolectric.buildActivity(MainActivity::class.java, intent)
        Activity::class.java.getDeclaredField("mLastNonConfigurationInstances")
            .apply { isAccessible = true }.set(next.get(), kept)
        return next.create(Bundle()).get()
    }

    @Test
    fun `a tapped notification is still opened if the phone is turned meanwhile, but only once`() {
        val tapped = Notice.Test.intent(RuntimeEnvironment.getApplication())
        val first = Robolectric.buildActivity(MainActivity::class.java, tapped).create().get()
        val second = first.turned()
        assertEquals(Tap.TestAlarm, second.waitingTap.tap.value)
        second.waitingTap.done()
        assertNull(second.turned().waitingTap.tap.value)
    }

    @Test
    fun `every part can be created in a build with a server`() {
        assertTrue(SquadRepository::class in createEverything(SharedConfig("https://example.supabase.co", "key")))
    }

    @Test
    fun `every part can be created in a build without a server`() {
        assertTrue(SquadRepository::class !in createEverything(SharedConfig("", "")))
    }

    @OptIn(KoinInternalApi::class)
    private fun createEverything(config: SharedConfig): Set<KClass<*>> {
        stopApp() // The one that the application has started.
        val koin = startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            modules(sharedModule(config), androidSharedModule, appModule)
            modules(module { single<OfflineMaps> { NoOfflineMaps } })
        }.koin
        val parts = koin.instanceRegistry.instances.values.map { it.beanDefinition }
            .filter { it.primaryType != PhoneOfflineMaps::class }
        for (part in parts) koin.get<Any>(part.primaryType, part.qualifier) { parametersOf(1L, "room") }
        shadowOf(RuntimeEnvironment.getApplication().mainLooper).idle()
        val viewModels = setOf(
            TrekViewModel::class, HistoryViewModel::class, TrekDetailsViewModel::class, SquadViewModel::class,
            VoiceViewModel::class, SosViewModel::class, OfflineMapsViewModel::class, ProfileViewModel::class,
            ChatListViewModel::class, ChatViewModel::class, PushViewModel::class,
        )
        val types = parts.map { it.primaryType }.toSet()
        assertEquals(viewModels, types intersect viewModels)
        return types
    }
}
