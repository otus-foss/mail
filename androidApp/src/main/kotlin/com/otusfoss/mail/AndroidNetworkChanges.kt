package com.otusfoss.mail

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network

/**
 * Calls [changed] each time the device's requests move to another network, such as from Wi-Fi to
 * mobile data or into a VPN. Android reports the current network at once and says nothing here
 * about changes within it, such as its signal or whether it is metered.
 */
internal class AndroidNetworkChanges(
    private val changed: () -> Unit,
) : ConnectivityManager.NetworkCallback() {
    private var current: Network? = null

    override fun onAvailable(network: Network) {
        val before = current
        current = network
        if (before != null && before != network) changed()
    }

    /** Follows the network for as long as the process lives. */
    fun follow(context: Context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return
        try {
            connectivity.registerDefaultNetworkCallback(this)
        } catch (expected: SecurityException) {
            // Some Android 11 phones refuse although Mail has the permission. Coming on screen still closes them.
        }
    }
}
