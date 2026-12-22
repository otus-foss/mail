package com.otusfoss.mail

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.reminders.domain.Reminder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The background check, as it runs with Mail closed or after the phone was off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class ReminderWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val now = Clock.System.now()

    @Before
    fun testWorkManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
    }

    @Test
    fun aDraftDueWhileThePhoneWasOffAlertsOnceAndTheNextReminderIsQueued() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val due = draft("Trip plan")
        val later = draft("Garden")
        val reminders = checkNotNull(app.stores.reminders)
        reminders.write(listOf(due.remindedAt(now - 2.hours), later.remindedAt(now + 5.hours)).associateBy { it.mail })

        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(ListenableWorker.Result.success(), run())

        val shown = alerts().single()
        assertEquals("Trip plan", shown.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("new_mail", shown.channelId)
        assertEquals(
            listOf(due.id),
            reminders
                .read()
                .values
                .filterNot { it.waits }
                .map { it.emailId },
        )
        val next = queued()
        assertTrue(next.nextScheduleTimeMillis > (now + 4.hours).toEpochMilliseconds())
        assertEquals(NetworkType.NOT_REQUIRED, next.constraints.requiredNetworkType)
    }

    private fun run(): ListenableWorker.Result =
        runBlocking { TestListenableWorkerBuilder<ReminderWorker>(app).build().doWork() }

    private fun draft(subject: String): WaitingDraft {
        val id = "device-draft:$subject"
        val sender = MailSender("Ada", "ada@example.org")
        val waiting = WaitingDraft(id, Draft("ada", from = sender, subject = subject), now.toEpochMilliseconds())
        checkNotNull(app.stores.waiting.drafts).update { it + (id to waiting) }
        return waiting
    }

    private fun WaitingDraft.remindedAt(at: Instant) =
        Reminder("ada", id, at.toEpochMilliseconds(), (now - 9.hours).toEpochMilliseconds(), draft = true)

    private fun alerts(): List<Notification> =
        (app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .activeNotifications
            .map { it.notification }
            .filter { it.flags and Notification.FLAG_GROUP_SUMMARY == 0 }

    private fun queued(): WorkInfo =
        WorkManager
            .getInstance(app)
            .getWorkInfosForUniqueWork("reminders")
            .get()
            .single { !it.state.isFinished }
}
