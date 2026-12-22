package com.otusfoss.mail

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.messages.domain.MailAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.time.Clock

/** The alert of a tapped Reply button goes, without the main thread waiting for alerts that post. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class AlertOpenActivityTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun tags() = manager.activeNotifications.map { it.tag }.toSet()

    /** What a tap on the Reply button of m1's alert starts. */
    private fun tapReply() {
        val posted = manager.activeNotifications.single { it.tag == "ada/m1" }.notification
        val reply = posted.actions.single { it.title == "Reply" }
        val intent: Intent = shadowOf(reply.actionIntent).savedIntent
        assertTrue(
            Robolectric
                .buildActivity(AlertOpenActivity::class.java, intent)
                .create()
                .get()
                .isFinishing,
        )
    }

    @Test
    fun repliedAlertGoesOffTheMainThreadAlsoWhenTappedTwice() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MailNotifications(
            app,
            chosenActions = { listOf(MailAction.Reply) },
        ).show(listOf(mail("m1").copy(canSend = true)))
        val posting = CountDownLatch(1)
        val release = CountDownLatch(1)
        var gaveUp = false
        // Another alert posts meanwhile, holding the lock a clear waits for.
        val other =
            thread {
                MailNotifications(app, now = {
                    posting.countDown()
                    gaveUp = !release.await(10, TimeUnit.SECONDS)
                    Clock.System.now()
                }).show(listOf(mail("m2", login = "bob")))
            }
        assertTrue(posting.await(10, TimeUnit.SECONDS))

        tapReply()
        tapReply()

        assertFalse("The activity waited for the post to end", gaveUp)
        release.countDown()
        other.join()
        // The clear runs off the main thread, so the alert takes a moment to go.
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while ("ada/m1" in tags() && System.nanoTime() < deadline) Thread.sleep(10)
        assertEquals(setOf("bob/m2", "bob"), tags())
    }
}
