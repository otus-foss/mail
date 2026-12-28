package com.otusfoss.mail

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Instant
import com.otusfoss.core.designsystem.R as DesignR

/**
 * An alert about mail with a one-time code offers Copy code as a chip beside its buttons, or as
 * the first button before Android 10, and a press copies the code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertCopyTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val plain =
        NewMail("ada", "m1", "Grace", "Your code", "482913 is your code", Instant.parse("2026-10-14T08:00:00Z"))
            .copy(mailboxRoles = setOf(MailboxRole.Inbox, MailboxRole.Archive, MailboxRole.Trash))
    private val mail = plain.copy(code = "482913")
    private val chosen = listOf(MailAction.Trash, MailAction.Archive, MailAction.Flag)

    @Before
    fun freshNotificationsAndWork() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    private fun alert(shown: NewMail = mail): Notification {
        MailNotifications(app, { chosen }) { PreviewChoices() }.show(listOf(shown))
        return manager.activeNotifications.single { it.tag == "ada/m1" }.notification
    }

    private fun titles(actions: List<Notification.Action>): List<String> = actions.map { it.title.toString() }

    private fun copied(): String? =
        app
            .getSystemService(ClipboardManager::class.java)
            .primaryClip
            ?.getItemAt(0)
            ?.text
            ?.toString()

    private fun queued(): Int =
        WorkManager
            .getInstance(app)
            .getWorkInfosByTag(AlertActionWorker::class.java.name)
            .get()
            .size

    @Test
    fun aCodeIsAChipBesideAllThreeChosenButtons() {
        val shown = alert()
        assertEquals(listOf("Copy code"), titles(shown.contextualActions))
        assertEquals(listOf("Delete", "Archive", "Flag", "Copy code"), titles(shown.actions.toList()))
        assertFalse(shown.allowSystemGeneratedContextualActions)
        val chip = shown.contextualActions.single()
        assertTrue(chip.isAuthenticationRequired)
        assertEquals(DesignR.drawable.otus_mail_alert_copy_code, chip.getIcon().resId)
        assertEquals(app.packageName, chip.getIcon().resPackage)
    }

    @Test
    fun anAlertOnALockedDeviceShowsTheCodeAsDotsAndKeepsCopyCode() {
        val keyguard = shadowOf(app.getSystemService(KeyguardManager::class.java))
        val arriving =
            mail.copy(sender = "Bank 482913", subject = "482 913 is your code", preview = "Enter 482-913 to sign in")
        keyguard.setIsDeviceLocked(true)
        val locked = alert(arriving)

        assertEquals("Bank ••••••", locked.words(Notification.EXTRA_TITLE))
        assertEquals("•••••• is your code", locked.words(Notification.EXTRA_TEXT))
        assertEquals("•••••• is your code\nEnter •••••• to sign in", locked.words(Notification.EXTRA_BIG_TEXT))
        assertEquals(listOf("Copy code"), titles(locked.contextualActions))
        assertTrue(locked.contextualActions.single().isAuthenticationRequired)

        keyguard.setIsDeviceLocked(false)
        assertEquals("\u2066482 913\u2069 is your code", alert(arriving).words(Notification.EXTRA_TEXT))
    }

    @Test
    fun aLockedDeviceShowsMailWithoutACodeAsItIs() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(true)
        val shown = alert(plain.copy(subject = "Order 482913 shipped"))
        assertEquals("Order 482913 shipped", shown.words(Notification.EXTRA_TEXT))
    }

    private fun Notification.words(extra: String) = extras.getCharSequence(extra).toString()

    @Test
    fun mailWithoutACodeAndAlertsThatHideTheMessageHaveNoChip() {
        val shown = alert(plain)
        assertEquals(emptyList<Notification.Action>(), shown.contextualActions)
        assertTrue(shown.allowSystemGeneratedContextualActions)
        assertNull(alert().publicVersion.actions)
        MailNotifications(app, { chosen }) { PreviewChoices(all = NotificationPreviews.Hidden) }.show(listOf(mail))
        assertNull(
            manager.activeNotifications
                .single { it.tag == "ada/m1" }
                .notification.actions,
        )
    }

    @Test
    @Config(sdk = [28])
    fun beforeAndroid10ACodeIsTheFirstOfThreeButtons() {
        assertEquals(listOf("Copy code", "Delete", "Archive"), titles(alert().actions.toList()))
    }

    @Test
    fun copyCodeCopiesTheCodeClearsTheAlertAndMarksItRead() {
        val copy = alert().actions.single { it.title.toString() == "Copy code" }
        AlertActionReceiver(Dispatchers.Unconfined).onReceive(app, shadowOf(copy.actionIntent).savedIntent)
        assertEquals("482913", copied())
        assertEquals(emptyList<String>(), manager.activeNotifications.map { it.tag })
        assertEquals(1, queued())
    }

    private fun codesEndAt(expiry: String) = mail.copy(codeExpiresAt = Instant.parse(expiry))

    private fun press(
        notification: Notification,
        title: String,
    ) {
        val button = notification.actions.single { it.title.toString() == title }
        AlertActionReceiver(Dispatchers.Unconfined).onReceive(app, shadowOf(button.actionIntent).savedIntent)
    }

    @Test
    fun aCodeThatEndedBeforeTheCheckFoundItsMailIsAnAlertLikeAnyOtherWithoutCopyCode() {
        val ended = codesEndAt("2026-10-14T08:11:00Z")

        MailNotifications(app, { listOf(MailAction.Read, MailAction.Archive) }) { PreviewChoices() }
            .show(listOf(ended))

        val shown = manager.activeNotifications.single { it.tag == "ada/m1" }.notification
        assertEquals(listOf("Mark read", "Archive"), titles(shown.actions.toList()))
        assertFalse("The system would offer to copy the code", shown.allowSystemGeneratedContextualActions)
        assertEquals(0L, shown.timeoutAfter)
        assertNull(shown.deleteIntent)
    }

    @Test
    fun aLateCopyCodeCopiesNothingButMarksReadAndClears() {
        // Posted in time, pressed after the code ended, as on an alert Android 7 keeps showing.
        MailNotifications(app, { chosen }, now = { Instant.parse("2026-10-14T08:00:00Z") }) { PreviewChoices() }
            .show(listOf(codesEndAt("2026-10-14T08:11:00Z")))

        press(manager.activeNotifications.single { it.tag == "ada/m1" }.notification, "Copy code")

        assertNull(copied())
        assertEquals(emptyList<String>(), manager.activeNotifications.map { it.tag })
        assertEquals(1, queued())
    }

    @Test
    fun copyCodeCopiesWhileTheCodeStillWorks() {
        press(alert(codesEndAt("2100-01-01T00:00:00Z")), "Copy code")

        assertEquals("482913", copied())
    }

    @Test
    fun copyCodeCopiesAnOldCodeWhileFindDatesInMailIsOff() {
        val store = AndroidMailBehaviorStore(app)
        val saved = store.read()
        store.write(saved.copy(read = saved.read.copy(findDates = false)))

        press(alert(codesEndAt("2026-10-14T08:11:00Z")), "Copy code")

        assertEquals("482913", copied())
    }

    @Test
    fun aCodeTheSenderWroteInGroupsReadsLeftToRightAndCopiesAsDigits() {
        val spaced = mail.copy(subject = "482 913 is your code", preview = "Code: 482-913. Order 14829137.")

        val shown = alert(spaced)
        press(shown, "Copy code")

        val text = shown.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertEquals("\u2066482 913\u2069 is your code", text)
        assertEquals(
            "\u2066482 913\u2069 is your code\nCode: \u2066482-913\u2069. Order 14829137.",
            shown.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString(),
        )
        assertEquals("482913", copied())
    }
}
