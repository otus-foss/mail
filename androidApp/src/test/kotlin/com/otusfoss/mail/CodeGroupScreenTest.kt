package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CodeGroupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val notice = "This is a test email for Otus Mail. No sign-in was requested."

    private fun delivery(
        second: String,
        code: String,
    ) = ReadViewFixtures.digest.copy(
        id = second,
        emailId = second,
        sender = MailSender("Ruby Labs", "login@rubylabs.design", brandDomain = "rubylabs.design"),
        to = listOf(MailSender("Otus", "otus@example.org")),
        subject = "Your verification code is $code",
        body = "Your verification code is $code.\n\n$notice",
        preview = "Your verification code is $code. $notice",
        arrived = Instant.parse("2026-10-31T02:26:${second}Z"),
        received = ReceivedAt(PinnedToday.toString(), "02:26"),
    )

    @Test
    fun repeatedCodeInDarkMode() = checkInbox(ThemeBase.Black)

    @Test
    fun repeatedCodeInLightMode() = checkInbox(ThemeBase.Light)

    private fun MailMessage.thread(count: Int) =
        copy(
            conversation =
                MailConversation(
                    threadId = id,
                    messageCount = count,
                    last = ThreadEmail(sender, to, received),
                    senders = listOf(sender),
                    answered = false,
                    members = emptyList(),
                ),
        )

    private fun checkInbox(theme: ThemeBase) {
        val rest = ControlPanelFixtures.messages
        val threads = listOf(rest[0].thread(12), rest[1].thread(3), rest[2], rest[3], rest[4].thread(4))
        val newest = delivery("24", "735184")
        val earlier =
            delivery("21", "190644").copy(
                received = ReceivedAt(PinnedToday.toString(), "01:21"),
                arrived = Instant.parse("2026-10-31T01:21:00Z"),
            )
        val messages = listOf(newest, delivery("23", "296473"), earlier)
        val read =
            ReadViewFixtures.read(emptyList()) {
                loadContent = {
                    val code = findSignInCode(CodeMail(it.subject, listOf(it.body)))
                    flowOf(MessageContent(it.body, false, null, signInCode = code))
                }
            }
        val context =
            inboxContext {
                readView =
                    ReadView { page ->
                        MessageScreen(page.message, ReadViewFixtures.actions(), read, page.close)
                    }
            }
        compose.show {
            CompositionLocalProvider(LocalToday provides PinnedToday) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) {
                        InboxScreen(messages.take(2) + threads + messages.last() + rest.drop(5), context = context)
                    }
                }
            }
        }
        compose.withStatusBar()
        compose.onNodeWithText(newest.subject).assertIsDisplayed()
        compose.onNodeWithText(messages[1].subject).assertDoesNotExist()
        compose.onNodeWithText(messages.last().subject).assertIsDisplayed()
        compose.onNodeWithText("735 184", substring = true).assertIsDisplayed()
        compose.screenshot("codes/group_${theme.name.lowercase()}")
        compose.onNodeWithText(newest.subject).performClick()
        compose.shown("Copy").assertIsDisplayed()
        compose.shown("2 messages").assertIsDisplayed()
    }
}
