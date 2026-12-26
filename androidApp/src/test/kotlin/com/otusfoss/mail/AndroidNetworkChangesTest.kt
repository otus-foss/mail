package com.otusfoss.mail

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork

@RunWith(RobolectricTestRunner::class)
class AndroidNetworkChangesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val wifi = ShadowNetwork.newInstance(1)
    private val mobile = ShadowNetwork.newInstance(2)
    private var changes = 0
    private val network = AndroidNetworkChanges { changes++ }

    @Test
    fun theReportOnRegistrationIsNoChange() {
        network.onAvailable(wifi)
        assertEquals(0, changes)
    }

    @Test
    fun eachMoveToAnotherNetworkCountsOnce() {
        listOf(wifi, mobile, wifi, wifi).forEach(network::onAvailable)
        assertEquals(2, changes)
    }

    @Test
    fun aNetworkAfterALossCountsAndTheLossDoesNot() {
        network.onAvailable(wifi)
        network.onLost(wifi)
        assertEquals(0, changes)
        network.onAvailable(mobile)
        assertEquals(1, changes)
    }

    @Test
    fun changesWithinANetworkDoNotCount() {
        network.onAvailable(wifi)
        repeat(20) {
            network.onCapabilitiesChanged(wifi, NetworkCapabilities())
            network.onLinkPropertiesChanged(wifi, LinkProperties())
            network.onBlockedStatusChanged(wifi, it % 2 == 0)
        }
        assertEquals(0, changes)
    }

    @Test
    fun followingRegistersForTheDefaultNetwork() {
        network.follow(context)
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        assertTrue(network in shadowOf(connectivity).networkCallbacks)
    }
}
