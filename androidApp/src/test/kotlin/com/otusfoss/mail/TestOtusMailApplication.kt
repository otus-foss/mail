package com.otusfoss.mail

import android.os.Looper
import kotlinx.coroutines.job
import org.robolectric.Shadows.shadowOf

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
     * Work still running then would fail, and the failure would land in the next test. A step of it
     * on the main thread, which this holds, ends only when the thread runs what it was given.
     */
    override fun onTerminate() {
        val work = processScope.coroutineContext.job
        val main = shadowOf(Looper.getMainLooper())
        work.cancel()
        while (!work.isCompleted) {
            main.idle()
            Thread.sleep(1)
        }
        super.onTerminate()
    }
}
