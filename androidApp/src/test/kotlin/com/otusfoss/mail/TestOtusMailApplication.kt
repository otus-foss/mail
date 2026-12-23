package com.otusfoss.mail

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking

/**
 * The application Robolectric runs in place of [OtusMailApplication], which it finds by the `Test`
 * prefix. It starts as a device that has finished the first run, so tests of the app open on the
 * Inbox; a test of the first run itself saves the flag as false before it launches the activity.
 */
open class TestOtusMailApplication : OtusMailApplication() {
    override fun onCreate() {
        val store = AndroidMailBehaviorStore(this)
        store.write(store.read().copy(onboarded = true))
        super.onCreate()
    }

    /**
     * Robolectric calls this after each test, before it takes the app's files and databases away.
     * Work still running then would fail, and the failure would land in the next test.
     */
    override fun onTerminate() {
        runBlocking { processScope.coroutineContext.job.cancelAndJoin() }
        super.onTerminate()
    }
}
