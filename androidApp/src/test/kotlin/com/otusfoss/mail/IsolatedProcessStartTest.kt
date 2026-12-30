package com.otusfoss.mail

import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowProcess

/** Mail's application also starts in the PDF sandbox's process, where it may reach nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(application = IsolatedProcessApplication::class)
class IsolatedProcessStartTest {
    @Test
    fun theSandboxProcessStartsNoneOfMail() {
        val app = ApplicationProvider.getApplicationContext<IsolatedProcessApplication>()

        assertTrue(app.getSystemService(NotificationManager::class.java).notificationChannels.isEmpty())
    }
}

/** Mail as it starts in an isolated process, whose uid is not an app's. */
class IsolatedProcessApplication : OtusMailApplication() {
    override fun onCreate() {
        ShadowProcess.setUid(ISOLATED_UID)
        super.onCreate()
    }

    private companion object {
        const val ISOLATED_UID = 99_000
    }
}
