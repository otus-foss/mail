package com.otusfoss.mail

import androidx.work.ExistingWorkPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class UniqueRunTest {
    @Test
    fun aWakeDuringARunFollowsIt() {
        assertEquals(
            ExistingWorkPolicy.APPEND_OR_REPLACE to 500L,
            planRun(500, running = true, waitingMillis = 100, keepEarlier = true),
        )
        assertEquals(
            ExistingWorkPolicy.APPEND_OR_REPLACE to 500L,
            planRun(500, running = true, waitingMillis = 100, keepEarlier = false),
        )
    }

    @Test
    fun theOutboxKeepsTheEarlierTime() {
        assertEquals(
            ExistingWorkPolicy.REPLACE to 100L,
            planRun(500, running = false, waitingMillis = 100, keepEarlier = true),
        )
        assertEquals(
            ExistingWorkPolicy.REPLACE to 100L,
            planRun(100, running = false, waitingMillis = 500, keepEarlier = true),
        )
        assertEquals(
            ExistingWorkPolicy.REPLACE to 500L,
            planRun(500, running = false, waitingMillis = null, keepEarlier = true),
        )
    }

    @Test
    fun theImagePrefetchTakesTheLatestWake() {
        assertEquals(
            ExistingWorkPolicy.REPLACE to 500L,
            planRun(500, running = false, waitingMillis = 100, keepEarlier = false),
        )
    }
}
