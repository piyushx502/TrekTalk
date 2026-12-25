package com.trektalk.app.phone

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class AndroidPhoneNetworkTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = shadowOf(app.getSystemService(ConnectivityManager::class.java))
    private val phone = AndroidPhoneNetwork(app)

    private fun change(isFree: Boolean, network: Network = ShadowNetwork.newInstance(1)) {
        val capabilities = ShadowNetworkCapabilities.newInstance()
        if (isFree) shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        for (callback in manager.networkCallbacks) callback.onCapabilitiesChanged(network, capabilities)
    }

    @Test
    fun `it follows the phone from Wi-Fi to mobile data and to no signal`() {
        assertFalse("nothing is known yet", phone.isFree.value)
        change(isFree = true)
        assertTrue(phone.isFree.value)
        change(isFree = false)
        assertFalse(phone.isFree.value)
        change(isFree = true)
        for (callback in manager.networkCallbacks) callback.onLost(ShadowNetwork.newInstance(1))
        assertFalse(phone.isFree.value)
    }
}
