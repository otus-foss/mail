package com.otusfoss.mail

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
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

    @Test
    fun anAlarmWakesThePhoneWithinTenMinutesAndANewTimeReplacesIt() {
        ReminderWorker.wake(app, now + 5.hours).get()
        ReminderWorker.wake(app, now + 2.hours).get()

        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.getType())
        assertEquals((now + 2.hours).toEpochMilliseconds(), alarm.triggerAtMs)
        assertEquals(10.minutes.inWholeMilliseconds, alarm.windowLengthMs)
    }

    @Test
    fun theAlarmBringsBackWhatIsDueWithoutWaitingForQueuedWork() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val due = draft("Trip plan")
        checkNotNull(app.stores.reminders).write(listOf(due.remindedAt(now)).associateBy { it.mail })

        ReminderAlarmReceiver().onReceive(app, Intent())

        val run = work("reminders-now").single()
        assertEquals(0, run.initialDelayMillis)
        assertEquals("Trip plan", awaitAlert().extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    /** The worker posts from its own thread. */
    private fun awaitAlert(): Notification {
        val end = Clock.System.now() + 5.seconds
        while (alerts().isEmpty() && Clock.System.now() < end) Thread.sleep(20)
        return alerts().single()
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

    private fun queued(): WorkInfo = work("reminders").single { !it.state.isFinished }

    private fun work(name: String): List<WorkInfo> = WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get()
}
