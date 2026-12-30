package com.otusfoss.mail

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The cache trim that starts with the app ends with its test, however long it takes. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SlowStorageApplication::class)
class StartupWorkTest {
    @Test
    fun theCacheTrimIsOverOnceTheAppIsTornDown() {
        val app = ApplicationProvider.getApplicationContext<SlowStorageApplication>()
        assertTrue("The trim starts with the app", app.reading.await(10, TimeUnit.SECONDS))
        app.onTerminate()
        assertTrue("The trim outlasted the app", app.hasRead)
    }
}

/** An app whose files folder, which the cache trim opens first, is slow to answer. */
class SlowStorageApplication : TestOtusMailApplication() {
    val reading = CountDownLatch(1)

    @Volatile
    var hasRead = false
        private set

    override fun getFilesDir(): File {
        reading.countDown()
        Thread.sleep(SLOW_READ_MILLIS)
        return super.getFilesDir().also { hasRead = true }
    }

    private companion object {
        const val SLOW_READ_MILLIS = 500L
    }
}
