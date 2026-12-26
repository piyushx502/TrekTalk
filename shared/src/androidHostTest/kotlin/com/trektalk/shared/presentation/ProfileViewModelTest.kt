package com.trektalk.shared.presentation

import com.trektalk.shared.data.phone.FakePhone
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.presentation.profile.ProfileViewModel
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest : PhonesTest() {
    @After
    fun reset() = Dispatchers.resetMain()

    @Test
    fun `when photos load is chosen here and stays after a new start`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val asha = Phone(this, server(), "Asha")
        val treks = TrekRepository(asha.database.trekDao(), FakePhone(), EmptyCoroutineContext, EmptyCoroutineContext)
        val model = ProfileViewModel(treks, AppSettings(asha.settings), EmptyCoroutineContext) { asha.now() * 1000 }
        backgroundScope.launch { model.state.collect { } }
        runCurrent()
        assertEquals(PhotoLoading.Always, model.state.value.photoLoading)
        model.setPhotoLoading(PhotoLoading.AfterTap)
        runCurrent()
        assertEquals(PhotoLoading.AfterTap, model.state.value.photoLoading)
        assertEquals(
            PhotoLoading.AfterTap,
            ProfileViewModel(treks, AppSettings(asha.settings)).state.value.photoLoading,
        )
    }

    @Test
    fun `the totals are worked out in the background`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val asha = Phone(this, server(), "Asha")
        val treks = TrekRepository(asha.database.trekDao(), FakePhone(), EmptyCoroutineContext, EmptyCoroutineContext)
        val background = TestCoroutineScheduler()
        val model = ProfileViewModel(treks, AppSettings(asha.settings), StandardTestDispatcher(background))
        backgroundScope.launch { model.state.collect { } }
        runCurrent()
        assertNull(model.state.value.totals)
        background.runCurrent()
        runCurrent()
        assertEquals(0, model.state.value.totals?.count)
    }
}
