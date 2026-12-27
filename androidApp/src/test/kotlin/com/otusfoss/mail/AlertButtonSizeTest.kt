package com.otusfoss.mail

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import kotlin.concurrent.thread
import kotlin.time.Clock
import kotlin.time.Instant

/** A button of an alert works whatever the size of its mail, and queues its change before the alert goes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class AlertButtonSizeTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val crowd = List(1_000) { "person$it@example.org" } + "ada@example.org"
    private val changes =
        listOf(MailAction.Trash, MailAction.Archive, MailAction.Spam, MailAction.Read, MailAction.Flag, MailAction.Mute)

    private val huge =
        NewMail(
            // The longest login id and Email id there are.
            loginId = "u".repeat(254) + " https://mail.example.org/.well-known/jmap",
            emailId = "m".repeat(255),
            sender = "\u0001".repeat(250_000),
            subject = "\u4E2D".repeat(250_000),
            preview = "\uD83D\uDE00".repeat(125_000),
            receivedAt = Instant.parse("2026-10-14T08:00:00Z"),
            recipients = crowd,
            mailboxRoles = MailboxRole.entries.toSet(),
            canSend = true,
            code = "482913",
        )

    @Before
    fun allowNotificationsAndStartWorkAfresh() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    private fun alert(): Notification = manager.activeNotifications.single { it.tag != huge.loginId }.notification

    private fun post(
        vararg chosen: MailAction,
        mail: NewMail = huge,
    ) = MailNotifications(app, { chosen.toList() }) { PreviewChoices() }.show(listOf(mail))

    private fun queued() =
        WorkManager
            .getInstance(app)
            .getWorkInfosByTag(AlertActionWorker::class.java.name)
            .get()
            .size

    private fun press(
        notification: Notification,
        button: Int,
    ) = AlertActionReceiver(Dispatchers.Unconfined)
        .onReceive(app, shadowOf(notification.actions[button].actionIntent).savedIntent)

    @Test
    fun everyButtonOfAHugeMailQueuesItsChangeAndThenClearsTheAlert() {
        changes.forEachIndexed { index, change ->
            // Without a code, since Copy code takes the place of Mark read.
            post(change, mail = huge.copy(code = null))
            press(alert(), button = 0)

            assertEquals("$change", index + 1, queued())
            assertEquals("$change", emptyList<String>(), manager.activeNotifications.map { it.tag })
        }
    }

    @Test
    fun copyCodeOfAHugeMailQueuesItsChangeToo() {
        post()

        press(alert(), button = 0)

        assertEquals(1, queued())
        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun replyOfAHugeMailCarriesOnlyItsIds() {
        post(MailAction.Reply)

        val reply = shadowOf(alert().actions[0].actionIntent).savedIntent

        assertEquals(AlertedMail(huge.loginId, huge.emailId), reply.repliedAlert())
        assertNull(reply.getStringExtra("com.otusfoss.mail.extra.MAIL"))
    }

    @Test
    fun theChangeIsSavedBeforeTheAlertGoes() {
        post(MailAction.Archive)
        val button = shadowOf(alert().actions[0].actionIntent).savedIntent
        var queuedWhileShowing = false

        // The time is read while an alert posts, which the press's clear waits for.
        MailNotifications(app, now = {
            val pressed = thread { AlertActionReceiver(Dispatchers.Unconfined).onReceive(app, button) }
            pressed.join(2_000)
            queuedWhileShowing = pressed.isAlive && queued() == 1
            Clock.System.now()
        }) { PreviewChoices() }.show(listOf(huge.copy(emailId = "other")))

        assertTrue("The change was not queued while its alert still showed", queuedWhileShowing)
    }

    @Test
    fun theLargestAlertThereIsFitsWhatWorkManagerTakes() {
        val widest = "\u0001".repeat(250_000)
        // Control characters take the most bytes, and one address this long is still carried.
        val mail =
            huge.copy(sender = widest, subject = widest, preview = widest, recipients = listOf("\u0001".repeat(499)))

        val input =
            Data
                .Builder()
                .putString("action", MailAction.Archive.name)
                .putMail(mail, app.storageCipher)
                .build()

        assertTrue(input.toByteArray().size <= Data.MAX_DATA_BYTES)
        assertEquals(1, input.mail(app.storageCipher)?.recipients?.size)
    }

    @Test
    fun aHugeAlertComesBackAfterAFailedChangeAndStaysHiddenWhereAnAddressHidesIt() {
        post(MailAction.Archive)
        val carried = checkNotNull(shadowOf(alert().actions[0].actionIntent).savedIntent.mail())

        // WorkManager refuses more than 10,240 bytes here.
        val input =
            Data
                .Builder()
                .putString("action", MailAction.Archive.name)
                .putMail(carried, app.storageCipher)
                .build()
        assertTrue(input.toByteArray().size <= Data.MAX_DATA_BYTES)

        val again = checkNotNull(input.mail(app.storageCipher))
        MailNotifications(app, { listOf(MailAction.Archive) }) { PreviewChoices() }
            .showFailed(again, MailAction.Archive)
        assertEquals("Archive didn't work", alert().extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())

        val hidden = PreviewChoices().withAddress(huge.loginId, "ada@example.org", NotificationPreviews.Hidden)
        MailNotifications(app, { listOf(MailAction.Archive) }) { hidden }.showFailed(again, MailAction.Archive)
        assertEquals("New mail", alert().extras.getString(Notification.EXTRA_TITLE))
        assertNull(alert().actions)
    }
}
