package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Scheduled folder, whose rows say when their mail goes out. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class ScheduledScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val waiting =
        listOf(
            waiting("Legal team", "Signed contract", ReceivedAt("2026-10-30", "18:00"), listOf("contract.pdf")),
            waiting("Grace Holm", "Happy birthday", ReceivedAt("2026-11-02", "08:00")),
        )

    @Test
    fun scheduledMail() =
        listOf(ThemeBase.Otus, ThemeBase.Light).forEach { base ->
            val list = DateList(LocalDateTime(2026, 10, 30, 10, 0), waiting, dates = emptyMap())
            compose.showDateList(list, base, status = InboxStatus(connected = true)) {
                val page = ListBase.folder("Scheduled", InboxPill.Filter.entries, ListKind.Scheduled)
                title = page.title
                pills = page.pills
                searchPrompt = page.searchPrompt
                filterOptions = filterOptions.copy(kind = page.kind, folders = false)
            }
            compose.onNodeWithText("Today, 18:00", useUnmergedTree = true).assertExists()
            compose.screenshot("scheduled/page_${base.name.lowercase()}")
        }

    private fun waiting(
        to: String,
        subject: String,
        goes: ReceivedAt,
        files: List<String> = emptyList(),
    ) = MailMessage(
        id = subject,
        sender = MailSender("Alex Ruby", OWN),
        subject = subject,
        body = "",
        received = goes,
        location =
            MailLocation("Scheduled", "Alex", "acc", accountAddress = OWN, mailboxRole = MailboxRole.Scheduled),
        attributes = MailAttributes(attachments = files),
        to = listOf(MailSender(to, "${to.lowercase().replace(' ', '.')}@example.org")),
    )

    private companion object {
        const val OWN = "alex@example.org"
    }
}
