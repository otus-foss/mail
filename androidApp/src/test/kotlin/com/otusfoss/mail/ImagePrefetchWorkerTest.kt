package com.otusfoss.mail

import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class ImagePrefetchWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()

    @Before
    fun testWorkManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
    }

    @Test
    fun theLatestDueTimeReplacesAStaleOneAndNeedsANetwork() {
        val now = Clock.System.now()
        ImagePrefetchWorker.wake(app, now + 10.minutes).get()
        ImagePrefetchWorker.wake(app, now + 2.hours).get()
        val run = waiting().single()
        assertEquals(WorkInfo.State.ENQUEUED, run.state)
        assertTrue(run.nextScheduleTimeMillis >= (now + 119.minutes).toEpochMilliseconds())
        assertEquals(NetworkType.CONNECTED, run.constraints.requiredNetworkType)
    }

    @Test
    fun theDirectRouteCancelsTheWork() {
        ImagePrefetchWorker.wake(app, Clock.System.now() + 10.minutes).get()
        ImagePrefetchWorker.wake(app, null).get()
        assertEquals(emptyList<WorkInfo>(), waiting())
    }

    @Test
    fun aNewMailCheckQueuesADiscoveryThatNeedsANetwork() {
        ImagePrefetchWorker.discover(app)
        val run = waiting("image-discovery").single()
        assertEquals(NetworkType.CONNECTED, run.constraints.requiredNetworkType)
        assertEquals(emptyList<WorkInfo>(), waiting())
    }

    private fun waiting(name: String = "image-prefetch"): List<WorkInfo> =
        WorkManager
            .getInstance(app)
            .getWorkInfosForUniqueWork(name)
            .get()
            .filterNot { it.state.isFinished }
}
