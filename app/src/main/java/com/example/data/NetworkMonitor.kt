package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live Wi-Fi / Mobile Data connectivity monitor powered by ConnectivityManager.NetworkCallback.
 */
class NetworkMonitor(context: Context) {
    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _connectionState = MutableStateFlow(readCurrentState())
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _connectionState.value = ConnectionState.CONNECTED
        }

        override fun onLost(network: Network) {
            _connectionState.value = readCurrentState()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            _connectionState.value = if (validated) ConnectionState.CONNECTED else ConnectionState.RECONNECTING
        }
    }

    fun start() {
        _connectionState.value = readCurrentState()
        try {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, callback)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        }
    }

    private fun readCurrentState(): ConnectionState {
        val active = cm.activeNetwork ?: return ConnectionState.OFFLINE
        val caps = cm.getNetworkCapabilities(active) ?: return ConnectionState.OFFLINE
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            ConnectionState.CONNECTED
        } else {
            ConnectionState.OFFLINE
        }
    }
}
