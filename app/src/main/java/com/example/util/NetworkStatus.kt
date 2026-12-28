package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the phone has internet right now (4.2: the "Offline" note in online rooms). */
object NetworkStatus {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    @Volatile
    private var started = false

    @Suppress("DEPRECATION")
    fun start(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            try {
                _online.value = cm.activeNetworkInfo?.isConnected ?: false
                cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) { _online.value = true }
                    override fun onLost(network: Network) { _online.value = false }
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        _online.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }
                })
            } catch (e: Exception) {
                _online.value = true
            }
        }
    }

    /** Tests: pretend to be on or offline. */
    internal fun setForTest(online: Boolean) {
        started = true
        _online.value = online
    }
}
