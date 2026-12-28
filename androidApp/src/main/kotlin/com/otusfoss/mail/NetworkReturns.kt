package com.otusfoss.mail

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Counts how often the device got a network while the process runs; null on one that does not tell. */
internal fun Context.networkReturns(): StateFlow<Int>? {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return null
    val returns = MutableStateFlow(0)
    val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = returns.update { it + 1 }
        }
    return try {
        connectivity.registerDefaultNetworkCallback(callback)
        returns.asStateFlow()
    } catch (expected: SecurityException) {
        // Some Android 11 devices refuse although Mail has the permission.
        null
    }
}
