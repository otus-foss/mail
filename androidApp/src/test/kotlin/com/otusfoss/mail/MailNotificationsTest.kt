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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A message as the new-mail check reports it. */
internal fun mail(
    id: String,
    login: String = "ada",
    subject: String = "Order shipped",
) = NewMail(login, id, "Grace", subject, "Your parcel is on its way", Instant.parse("2026-10-14T08:00:00Z"))

/** New mail becomes one notification per message plus a summary for each account. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class MailNotificationsTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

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
    fun aFloodedAccountMakesRoomForTheOthers() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Robolectric holds an app to 25 notifications, as Android 11 does.
        shadowOf(manager).setEnforceMaxNotificationLimit(true)
        val alerts = MailNotifications(app) { PreviewChoices() }
        alerts.show((1..50).map { mail("junk$it", login = "eve") })
        alerts.show(listOf(mail("bank")))

        val shown = alerts.showing()
        assertTrue(AlertedMail("ada", "bank") in shown)
        assertEquals(MOST_ALERTS, shown.size)
        // The oldest of the flood went.
        assertTrue(AlertedMail("eve", "junk50") in shown)
        assertFalse(AlertedMail("eve", "junk1") in shown)
    }

    @Test
    fun anIdWithASlashStillNamesItsAlert() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alerts = MailNotifications(app) { PreviewChoices() }
        alerts.show(listOf(mail("a/b")))
        assertEquals(setOf(AlertedMail("ada", "a/b")), alerts.showing())

        alerts.forget("ada")

        assertEquals(emptyList<String>(), manager.activeNotifications.map { it.tag })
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
    fun aFullShadeMakesRoomByDroppingTheOldestMailAlerts() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifications = MailNotifications(app) { PreviewChoices() }
        // The reminder and the code are the oldest, and stay.
        val kept = listOf(arrived(0).copy(returned = true), arrived(1).copy(code = "123456"))
        notifications.show(kept + (2..19).map(::arrived))
        assertEquals(MOST_ALERTS, notifications.showing().size)
        notifications.show(listOf(arrived(20, login = "bob"), arrived(21, login = "bob")))
        val expected = listOf(0, 1) + (4..19)
        assertEquals(
            expected.map { "ada/m$it" }.toSet() + setOf("ada", "bob/m20", "bob/m21", "bob"),
            manager.activeNotifications.map { it.tag }.toSet(),
        )
    }

    @Test
    fun moreMailThanFitsKeepsTheNewest() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MailNotifications(app) { PreviewChoices() }.show((1..60).map(::arrived))
        assertEquals(
            (41..60).map { "ada/m$it" }.toSet() + "ada",
            manager.activeNotifications.map { it.tag }.toSet(),
        )
    }

    /** Mail that arrived [second]s after the first. */
    private fun arrived(
        second: Int,
        login: String = "ada",
    ) = mail("m$second", login).let { it.copy(receivedAt = it.receivedAt + second.seconds) }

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
}
