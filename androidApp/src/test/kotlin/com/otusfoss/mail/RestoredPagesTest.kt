package com.otusfoss.mail

import android.os.Bundle
import android.os.Parcel
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Pages that open or come back before or beside other saved accounts, and what closed pages leave saved. */
@RunWith(RobolectricTestRunner::class)
class RestoredPagesTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun aLinkOpensWriteBeforeTheSavedAccountsAreRead() {
        val logins = CountDownLatch(1)
        val services = FakeFolderServer().services(store = HeldLogins(logins))
        services.requests.compose(ComposeRequest.New(subject = "From the link"))

        launchApp(services).use {
            compose.settlePages()
            logins.countDown()

            compose.waitForText("From the link")
        }
    }

    @Test
    fun aRestoredSignatureEditorAppearsOnceItsAccountLoads() {
        var services = FakeFolderServer().services()
        val behavior = MailBehaviorState()
        launchContent { App(services = services, behaviorState = behavior) }.use { activity ->
            compose.waitForText("Welcome")
            compose.openSettings("Mail behavior")
            compose.onNodeWithText("Signatures").performScrollTo().performClick()
            compose.waitForText("ada@example.org")
            compose.onNodeWithText("ada@example.org").performClick()
            compose.waitForNode(hasContentDescription("Copy signature"))
            // As after the system ended the app: new services, which have read no account yet.
            val logins = CountDownLatch(1)
            services = FakeFolderServer().services(store = HeldLogins(logins))

            activity.recreate()
            compose.settlePages()
            compose.onNodeWithContentDescription("Back").assertExists()
            logins.countDown()

            compose.waitForNode(hasContentDescription("Copy signature"))
        }
    }

    @Test
    fun aClosedReplyLeavesNoneOfItsTextInTheSavedState() {
        val services = FakeFolderServer().services()
        launchApp(services).use { activity ->
            compose.waitForText("Welcome")
            services.requests.compose(reply("SECRETBODY ".repeat(1_000)))
            compose.waitForText("Report")
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForText("Welcome")
            compose.waitForIdle()
            val state = Bundle()

            activity.onActivity {
                InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(it, state)
            }

            val parcel = Parcel.obtain().apply { writeBundle(state) }
            val bytes = parcel.marshall().also { parcel.recycle() }
            // A parcel holds text as 8 or 16 bits a character, the latter at an even or odd offset.
            val held =
                "SECRETBODY" in String(bytes, Charsets.UTF_8) ||
                    listOf(0, 1).any { "SECRETBODY" in String(bytes, it, bytes.size - it, Charsets.UTF_16LE) }
            assertFalse("The saved state holds the text of the closed reply", held)
        }
    }

    private fun reply(body: String): ComposeRequest {
        val ruby = MailSender("Ruby Stein", "ruby@studio.example", "ada")
        val me = MailSender("Ada", "ada@example.org", "ada")
        val original =
            OriginalMessage("ada", "m9", "Report", ruby, listOf(me), emptyList(), "2026-12-26 10:00", body)
        return ComposeRequest.Reply(original, all = false)
    }

    /** Reads no login until [opened] counts down, as protected storage can on a cold start. */
    private class HeldLogins(
        private val opened: CountDownLatch,
        private val kept: LoginStore = InMemoryLoginStore(),
    ) : LoginStore by kept {
        override fun logins(): List<JmapLogin> {
            opened.await(HOLD_SECONDS, TimeUnit.SECONDS)
            return kept.logins()
        }
    }

    private companion object {
        const val HOLD_SECONDS = 10L
    }
}
