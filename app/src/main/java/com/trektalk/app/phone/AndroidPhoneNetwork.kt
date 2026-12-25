package com.trektalk.app.phone

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.trektalk.shared.data.chat.PhoneNetwork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Listens for as long as the app runs. While nothing is known, the network counts as one that costs money. */
class AndroidPhoneNetwork(context: Context) : PhoneNetwork {
    private val mutableIsFree = MutableStateFlow(false)
    override val isFree: StateFlow<Boolean> = mutableIsFree.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        // Also comes right after a new network was found, and when the user marks a Wi-Fi as one that costs money.
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            mutableIsFree.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }

        override fun onLost(network: Network) {
            mutableIsFree.value = false
        }
    }

    init {
        try {
            context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback)
        } catch (e: RuntimeException) {
            // Then photos load after a tap, as on mobile data.
            Log.w("PhoneNetwork", "Android does not tell about the network: ${e::class.simpleName}")
        }
    }
}
