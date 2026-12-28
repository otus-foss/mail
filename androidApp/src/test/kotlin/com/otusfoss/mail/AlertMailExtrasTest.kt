package com.otusfoss.mail

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/**
 * Alert buttons and their queued changes outlive an update, so this build reads what the build
 * before it wrote: separate extras, and "MarkRead" for Mark read. The keys are spelled out, since
 * renaming one would lose what earlier builds saved.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class AlertMailExtrasTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()

    /** Each test counts only the work it queued itself, whatever ran before it. */
    @Before
    fun freshWork() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    private val mail =
        NewMail(
            "ada",
            "m1",
            "Grace",
            "Order shipped",
            "On its way",
            Instant.parse("2026-10-14T08:00:00Z"),
            recipients = listOf("ada@example.org"),
            mailboxRoles = setOf(MailboxRole.Inbox, MailboxRole.Archive),
            canSend = true,
        )

    private fun legacyIntent() =
        Intent(app, AlertActionReceiver::class.java)
            .setAction("MarkRead")
            .putExtra("com.otusfoss.mail.extra.LOGIN_ID", "ada")
            .putExtra("com.otusfoss.mail.extra.EMAIL_ID", "m1")
            // Builds before this one also wrote the account's name, which this build ignores.
            .putExtra("com.otusfoss.mail.extra.ACCOUNT", "Ada")
            .putExtra("com.otusfoss.mail.extra.SENDER", "Grace")
            .putExtra("com.otusfoss.mail.extra.SUBJECT", "Order shipped")
            .putExtra("com.otusfoss.mail.extra.PREVIEW", "On its way")
            .putExtra("com.otusfoss.mail.extra.RECEIVED", mail.receivedAt.toEpochMilliseconds())
            .putExtra("com.otusfoss.mail.extra.RECIPIENTS", arrayOf("ada@example.org"))
            .putExtra("com.otusfoss.mail.extra.ROLES", arrayOf("inbox", "archive"))
            .putExtra("com.otusfoss.mail.extra.CAN_SEND", true)

    @Test
    fun aButtonFromTheBuildBeforeReadsItsSeparateExtras() {
        assertEquals(mail, legacyIntent().mail())
        assertEquals(MailAction.Read, alertButton(legacyIntent().action))
    }

    @Test
    fun aButtonFromTheBuildBeforeClearsItsAlertAndQueuesTheChange() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MailNotifications(app) { PreviewChoices() }.show(listOf(mail))
        AlertActionReceiver(Dispatchers.Unconfined).onReceive(app, legacyIntent())
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertEquals(emptyList<String>(), manager.activeNotifications.map { it.tag })
        val queued = WorkManager.getInstance(app).getWorkInfosByTag(AlertActionWorker::class.java.name).get()
        assertEquals(1, queued.size)
    }

    @Test
    fun aChangeQueuedByTheBuildBeforeReadsItsSeparateFields() {
        val input =
            Data
                .Builder()
                .putString("com.otusfoss.mail.extra.LOGIN_ID", "ada")
                .putString("com.otusfoss.mail.extra.EMAIL_ID", "m1")
                .putString("com.otusfoss.mail.extra.ACCOUNT", "Ada")
                .putString("com.otusfoss.mail.extra.SENDER", "Grace")
                .putString("com.otusfoss.mail.extra.SUBJECT", "Order shipped")
                .putString("com.otusfoss.mail.extra.PREVIEW", "On its way")
                .putLong("com.otusfoss.mail.extra.RECEIVED", mail.receivedAt.toEpochMilliseconds())
                .putStringArray("com.otusfoss.mail.extra.RECIPIENTS", arrayOf("ada@example.org"))
                .putStringArray("com.otusfoss.mail.extra.ROLES", arrayOf("inbox", "archive"))
                .putBoolean("com.otusfoss.mail.extra.CAN_SEND", true)
                .build()
        assertEquals(mail, input.mail(app.storageCipher))
    }

    @Test
    fun queuedWorkKeepsNoMailTextOrPushKeyReadable() {
        val alert = Data.Builder().putMail(mail.copy(code = "918273"), app.storageCipher).build()
        val push =
            PushSyncWorker.endpoint("ada", "https://push.example/secret", "p256-key", "auth-key", app.storageCipher)

        val stored = (alert.toByteArray() + push.toByteArray()).toString(Charsets.ISO_8859_1)

        listOf("Grace", "Order shipped", "On its way", "918273", "ada@example.org", "push.example", "-key")
            .forEach { assertFalse(it, it in stored) }
        assertEquals("auth-key", push.sealed("auth", app.storageCipher))
    }

    @Test
    fun theAlertsJsonReadsWithAFieldThisBuildDoesNotKnow() {
        val written = mail.encoded().replaceFirst("{", "{\"later\":1,")
        val input =
            Data
                .Builder()
                .putString("com.otusfoss.mail.extra.LOGIN_ID", "ada")
                .putString("com.otusfoss.mail.extra.EMAIL_ID", "m1")
                .putString("com.otusfoss.mail.extra.MAIL", written)
                .build()
        assertEquals(mail, input.mail(app.storageCipher))
        assertEquals(
            mail,
            Data
                .Builder()
                .putMail(mail, app.storageCipher)
                .build()
                .mail(app.storageCipher),
        )
    }

    @Test
    fun anAlertOfTheBuildBeforeHasACodeWithoutAnEnd() {
        val written =
            """{"loginId":"ada","emailId":"m1","sender":"Grace","subject":"Your code","preview":"482913",""" +
                """"receivedAt":"2026-10-14T08:00:00Z","code":"482913"}"""

        val read = NewMail.decoded(written)

        assertEquals("482913", read?.code)
        assertNull(read?.codeExpiresAt)
        val ending = checkNotNull(read).copy(codeExpiresAt = Instant.parse("2026-10-14T08:11:00Z"))
        assertEquals(ending, NewMail.decoded(ending.encoded()))
    }
}
