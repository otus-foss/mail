package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.returnedLine
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Inbox with a sent mail that came back because nobody replied, above mail that was read. */
@RunWith(RobolectricTestRunner::class)
class ReturnedRowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val ruby = MailSender("Ruby Stein", "ruby@example.org")
    private val sam = MailSender("Sam", "sam@example.org")
    private val inbox = ReadViewFixtures.invoice.location

    private fun mail(
        id: String,
        from: MailSender,
        to: MailSender,
        subject: String,
        received: ReceivedAt,
    ) = MailMessage(
        id,
        from,
        subject,
        "",
        received,
        inbox.copy(mailboxIds = emptySet()),
        attributes = MailAttributes(unread = false),
        emailId = id,
        to = listOf(to),
    )

    private fun returned(recipients: List<MailSender>): MailMessage {
        val reason = ReminderReason.NoReply("budget@otus.example", recipients, sentAtMillis = 0, ReplyWait.Days(7))
        return mail(
            "budget",
            ReadViewFixtures.alex,
            ruby,
            "Budget for the trade fair",
            ReceivedAt("2026-10-30", "10:00"),
        ).copy(
            location = inbox.copy(mailbox = "Sent", mailboxIds = emptySet(), mailboxRole = MailboxRole.Sent),
            placedBy = RowPlacement(LocalDateTime(2026, 11, 6, 8, 0)),
            returnedLine = reason.returnedLine,
            awaited = recipients.first(),
        )
    }

    private val row = hasText("No reply from Ruby Stein", substring = true)

    private fun shot(
        name: String,
        theme: ThemeBase = ThemeBase.Otus,
        recipients: List<MailSender> = listOf(ruby),
    ) {
        show(theme, recipients)
        compose.screenshot("inbox/no_reply$name")
    }

    private fun show(
        theme: ThemeBase = ThemeBase.Otus,
        recipients: List<MailSender> = listOf(ruby),
    ) {
        val plans = mail("plans", sam, ReadViewFixtures.alex, "Weekend plans", ReceivedAt("2026-11-05", "18:20"))
        compose.show {
            OtusTheme(palette(theme)) {
                CompositionLocalProvider(LocalToday provides LocalDate(2026, 11, 6)) {
                    InboxScreen(
                        listOf(returned(recipients), plans),
                        context = inboxContext(),
                        messageActions = ReadViewFixtures.actions(),
                    )
                }
            }
        }
        compose.waitForNode(row)
    }

    @Test fun one() = shot("")

    @Test fun several() = shot("_several", recipients = listOf(ruby, sam, ReadViewFixtures.ada))

    @Test fun light() = shot("_light", ThemeBase.Light)

    @Test fun black() = shot("_black", ThemeBase.Black)

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi", fontScale = 2f)
    fun largeText() {
        show()
        compose.waitForIdle()
        // The row alone: at this text size the bar below comes out taller after some other tests.
        compose.onNode(row).captureRoboImage("src/test/screenshots/inbox/no_reply_large_text.png")
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h780dp-xxhdpi")
    fun rtl() = shot("_rtl", recipients = listOf(ruby, sam))
}
