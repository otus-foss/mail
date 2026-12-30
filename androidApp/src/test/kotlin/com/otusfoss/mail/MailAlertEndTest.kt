package com.otusfoss.mail

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.Executor
import kotlin.concurrent.thread
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** When an alert goes by itself or is cleared, and what stays behind. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class MailAlertEndTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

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
        AlertActionReceiver(Dispatchers.Unconfined).onReceive(app, shadowOf(gone).savedIntent)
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
        AlertActionReceiver(Dispatchers.Unconfined).onReceive(app, shadowOf(late).savedIntent)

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
    fun aClearThatComesWhileAlertsPostWaitsForThem() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MailNotifications(app).show(listOf(mail("m1")))
        lateinit var clearing: Thread
        var waited = false

        // The time is read while the second alert posts.
        MailNotifications(app, now = {
            clearing = thread { MailNotifications(app).clear(listOf(AlertedMail("ada", "m1"))) }
            clearing.join(500)
            waited = clearing.isAlive
            Clock.System.now()
        }).show(listOf(mail("m2")))
        clearing.join()

        assertTrue("The clear ran while an alert was posting", waited)
        assertEquals(setOf("ada/m2", "ada"), manager.activeNotifications.map { it.tag }.toSet())
    }

    @Test
    fun anAlertThatGoesByItselfIsHandledOffTheMainThread() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        codeAlerts(minutes = 0).show(listOf(codeMail("m1")))
        val gone = checkNotNull(posted("ada/m1").deleteIntent)
        manager.cancel("ada/m1", 1)
        val queued = mutableListOf<Runnable>()
        val background = Executor { queued += it }.asCoroutineDispatcher()

        AlertActionReceiver(background).onReceive(app, shadowOf(gone).savedIntent)
        assertEquals(listOf("ada"), manager.activeNotifications.map { it.tag })
        queued.forEach(Runnable::run)

        assertEquals(0, manager.activeNotifications.size)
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
