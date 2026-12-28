package com.otusfoss.mail

import android.app.Application
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowConnectivityManager

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [RefusingConnectivityManager::class])
class NetworkReturnsTest {
    @Test
    fun aDeviceThatRefusesToTellDoesNotEndTheApp() {
        assertNull(ApplicationProvider.getApplicationContext<Application>().networkReturns())
    }
}

/** Refuses as some Android 11 devices do, although the app has the permission. */
@Implements(ConnectivityManager::class)
class RefusingConnectivityManager : ShadowConnectivityManager() {
    @Implementation
    override fun registerDefaultNetworkCallback(networkCallback: ConnectivityManager.NetworkCallback): Unit =
        throw SecurityException("Package android does not belong to 10123")
}
