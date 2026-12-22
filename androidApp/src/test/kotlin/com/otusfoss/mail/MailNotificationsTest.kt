package com.otusfoss.mail

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** New mail becomes one notification per message plus a summary for each account. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class MailNotificationsTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun mail(
        id: String,
        login: String = "ada",
        subject: String = "Order shipped",
    ) = NewMail(login, id, "Grace", subject, "Your parcel is on its way", Instant.parse("2026-10-14T08:00:00Z"))

    @Test
    fun eachMessageIsShownAndGroupedByAccount() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifications = MailNotifications(app) { PreviewChoices() }
        notifications.show(listOf(mail("m1"), mail("m2", subject = " "), mail("m3", login = "bob")))
        val posted = manager.activeNotifications.associate { it.tag to it.notification }
        assertEquals(setOf("ada/m1", "ada/m2", "bob/m3", "ada", "bob"), posted.keys)
        val first = posted.getValue("ada/m1")
        assertEquals("Grace", first.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Order shipped", first.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(null, first.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertEquals(
            "(No subject)",
            posted
                .getValue("ada/m2")
                .extras
                .getCharSequence(Notification.EXTRA_TEXT)
                .toString(),
        )
        assertEquals("New mail", first.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(Notification.VISIBILITY_PRIVATE, first.visibility)
        assertEquals("mail/ada", first.group)
        assertTrue(posted.getValue("ada").flags and Notification.FLAG_GROUP_SUMMARY != 0)
    }

    @Test
    fun aDraftThatCameBackHasNoButtons() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alerts = MailNotifications(app, chosenActions = { listOf(MailAction.Read) }) { PreviewChoices() }
        alerts.show(listOf(mail("m1"), mail("d1").copy(draft = true)))
        val buttons = manager.activeNotifications.associate { it.tag to it.notification.actions?.size }
        assertEquals(1, buttons["ada/m1"])
        assertEquals(null, buttons["ada/d1"])
    }

    @Test
    fun byDefaultTheDeviceDecidesTheLockScreen() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AndroidNotificationPreviewStore(app).write(PreviewChoices())
        MailNotifications(app).show(listOf(mail("m1")))
        val posted = manager.activeNotifications.associate { it.tag to it.notification }
        assertEquals(Notification.VISIBILITY_PRIVATE, posted.getValue("ada/m1").visibility)
        // The summary never names the account, so it has nothing to hide on the lock screen.
        assertEquals(Notification.VISIBILITY_PUBLIC, posted.getValue("ada").visibility)
        assertEquals("New mail", posted.getValue("ada").extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Grace", posted.getValue("ada/m1").extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun anAccountCanHideItsMailWhileOthersShowIt() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AndroidNotificationPreviewStore(app).write(PreviewChoices().withLogin("bob", NotificationPreviews.Hidden))
        MailNotifications(app).show(listOf(mail("m1"), mail("m2", login = "bob")))
        val posted = manager.activeNotifications.associate { it.tag to it.notification }
        assertEquals("Grace", posted.getValue("ada/m1").extras.getString(Notification.EXTRA_TITLE))
        assertEquals("New mail", posted.getValue("bob/m2").extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun withoutPreviewsAlertsSayOnlyNewMail() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AndroidNotificationPreviewStore(app).write(PreviewChoices(all = NotificationPreviews.Hidden))
        MailNotifications(app).show(listOf(mail("m1")))
        manager.activeNotifications.map { it.notification }.forEach { shown ->
            assertEquals("New mail", shown.extras.getString(Notification.EXTRA_TITLE))
            val text =
                listOf(
                    Notification.EXTRA_TITLE,
                    Notification.EXTRA_TEXT,
                    Notification.EXTRA_SUB_TEXT,
                    Notification.EXTRA_BIG_TEXT,
                ).joinToString { shown.extras.getCharSequence(it).toString() }
            listOf("Grace", "Order shipped", "parcel", "ada").forEach { assertFalse(it, text.contains(it)) }
        }
    }

    @Test
    fun clearingAnAccountsLastMessageRemovesItsSummary() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifications = MailNotifications(app) { PreviewChoices() }
        notifications.show(listOf(mail("m1"), mail("m2"), mail("m3", login = "bob")))
        assertEquals(
            setOf(AlertedMail("ada", "m1"), AlertedMail("ada", "m2"), AlertedMail("bob", "m3")),
            notifications.showing(),
        )
        notifications.clear(listOf(AlertedMail("ada", "m1"), AlertedMail("bob", "m3")))
        assertEquals(setOf("ada/m2", "ada"), manager.activeNotifications.map { it.tag }.toSet())
    }

    @Test
    fun anAlertThatHidesItsMessageGoesWithItsSummary() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifications = MailNotifications(app) { PreviewChoices(all = NotificationPreviews.Hidden) }
        notifications.show(listOf(mail("m1")))
        assertEquals(setOf(AlertedMail("ada", "m1")), notifications.showing())
        notifications.clear(notifications.showing().toList())
        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun theSameEmailIdInTwoAccountsClearsOnlyItsOwnAlert() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifications = MailNotifications(app) { PreviewChoices() }
        notifications.show(listOf(mail("m1"), mail("m1", login = "bob")))
        notifications.clear(listOf(AlertedMail("ada", "m1")))
        assertEquals(setOf("bob/m1", "bob"), manager.activeNotifications.map { it.tag }.toSet())
    }

    @Test
    fun nothingIsPostedWithoutPermission() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MailNotifications(app).show(listOf(mail("m1")))
        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun theAppSchedulesTheBackgroundCheckAndChannel() {
        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork("new-mail-check").get()
        assertEquals(WorkInfo.State.ENQUEUED, work.single().state)
        assertEquals("New mail", manager.getNotificationChannel("new_mail").name)
        assertEquals("Background checks", manager.getNotificationChannel("background").name)
    }

    /** The alerts posted [minutes] after mail received at 08:00 whose code ends at 08:11. */
    private fun codeAlerts(
        minutes: Int,
        codesEnd: Boolean = true,
        choices: PreviewChoices = PreviewChoices(),
    ) = MailNotifications(
        app,
        codesEnd = { codesEnd },
        now = { Instant.parse("2026-10-14T08:00:00Z") + minutes.minutes },
    ) { choices }

    private fun codeMail(id: String) =
        mail(id).copy(code = "482913", codeExpiresAt = Instant.parse("2026-10-14T08:11:00Z"))

    private fun posted(tag: String) = manager.activeNotifications.single { it.tag == tag }.notification

    /** What Android does when an alert's time is up or the user swipes it away. */
    private fun goesByItself(tag: String) {
        val gone = checkNotNull(posted(tag).deleteIntent)
        manager.cancel(tag, 1)
        AlertActionReceiver().onReceive(app, shadowOf(gone).savedIntent)
    }

    @Test
    fun anAlertWithACodeGoesWhenTheCodeEnds() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        codeAlerts(minutes = 6).show(listOf(codeMail("m1"), mail("m2").copy(code = "135790")))

        assertEquals(5.minutes.inWholeMilliseconds, posted("ada/m1").timeoutAfter)
        assertNotNull(posted("ada/m1").deleteIntent)
        // A code that names no time keeps its alert.
        assertEquals(0L, posted("ada/m2").timeoutAfter)
        assertNull(posted("ada/m2").deleteIntent)
        assertEquals(0L, posted("ada").timeoutAfter)
    }

    @Test
    fun aLateDeleteIntentOfACodesAlertLeavesTheRemindersAlert() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        codeAlerts(minutes = 0).show(listOf(codeMail("m1")))
        val late = checkNotNull(posted("ada/m1").deleteIntent)

        val notifications = MailNotifications(app)
        notifications.clear(listOf(AlertedMail("ada", "m1")))
        notifications.show(listOf(mail("m1").copy(returned = true)))
        AlertActionReceiver().onReceive(app, shadowOf(late).savedIntent)

        assertEquals(setOf("ada/m1", "ada"), manager.activeNotifications.map { it.tag }.toSet())
    }

    @Test
    @Config(sdk = [34])
    fun upToAndroid14AnAlertThatMayFollowACodesAlertReplacesItsTimeout() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val never = 3650.days.inWholeMilliseconds
        val notifications = codeAlerts(minutes = 20)

        notifications.show(listOf(mail("m1").copy(returned = true), codeMail("m2").copy(returned = true), mail("m3")))
        notifications.showFailed(mail("m4"), MailAction.Read)

        assertEquals(never, posted("ada/m1").timeoutAfter)
        assertEquals("An ended code's alert has no end either", never, posted("ada/m2").timeoutAfter)
        assertEquals("A first alert replaces nothing", 0L, posted("ada/m3").timeoutAfter)
        assertEquals(never, posted("ada/m4").timeoutAfter)
    }

    @Test
    fun fromAndroid15AnAlertWithoutAnEndTakesNoTimeout() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        MailNotifications(app).show(listOf(mail("m1").copy(returned = true)))

        assertEquals(0L, posted("ada/m1").timeoutAfter)
    }

    @Test
    fun anAlertThatHidesItsMessageGoesWithItsCodeToo() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        codeAlerts(minutes = 0, choices = PreviewChoices(all = NotificationPreviews.Hidden))
            .show(listOf(codeMail("m1")))

        assertEquals(11.minutes.inWholeMilliseconds, posted("ada/m1").timeoutAfter)
        assertEquals("New mail", posted("ada/m1").extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun theSummaryGoesWithTheLastAlertThatGoesByItself() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        codeAlerts(minutes = 0).show(listOf(codeMail("m1"), codeMail("m2")))

        goesByItself("ada/m1")
        assertEquals(setOf("ada/m2", "ada"), manager.activeNotifications.map { it.tag }.toSet())

        goesByItself("ada/m2")
        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun noAlertGoesByItselfWhileFindDatesInMailIsOff() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        codeAlerts(minutes = 30, codesEnd = false).show(listOf(codeMail("m1")))

        assertEquals(0L, posted("ada/m1").timeoutAfter)
        assertNull(posted("ada/m1").deleteIntent)
        assertEquals(listOf("Copy code"), posted("ada/m1").actions.map { it.title.toString() }.filter { "Copy" in it })
    }
}
