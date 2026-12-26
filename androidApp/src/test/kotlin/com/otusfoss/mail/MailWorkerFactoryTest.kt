package com.otusfoss.mail

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MailWorkerFactoryTest {
    @Test
    fun aJobReportsItsStartAndWorkManagerMakesItsWorker() {
        var starts = 0
        val worker: ListenableWorker =
            TestListenableWorkerBuilder
                .from(ApplicationProvider.getApplicationContext<Context>(), NewMailWorker::class.java)
                .setWorkerFactory(MailWorkerFactory { starts++ })
                .build()
        assertEquals(1, starts)
        assertEquals(NewMailWorker::class, worker::class)
    }
}
