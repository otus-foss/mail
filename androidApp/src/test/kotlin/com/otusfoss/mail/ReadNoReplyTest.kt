package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.presentation.FolderCleanup
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.ReadServices
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Read view of a sent mail that came back because nobody replied, until somebody does. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class ReadNoReplyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val mara = MailSender("Mara König", "mara@example.org")
    private val reminders = DeviceReminders(store = null)
    private val waiting =
        Reminder(
            loginId = "acc",
            emailId = "budget",
            atMillis = millis(day = 6),
            setMillis = SENT,
            threadId = "",
            reason = ReminderReason.NoReply("budget@otus.example", listOf(mara), SENT, ReplyWait.Days(7)),
        )
    private val returned = waiting.copy(back = ReminderReturn(millis(day = 6), inInbox = false))

    /** What the app says of a message in Sent, whose bar then offers Follow up. */
    private val inSent =
        FolderCleanup(
            role = { MailboxRole.Sent },
            listRole = { MailboxRole.Inbox },
            onNotSpam = { _, _ -> },
            canDelete = { false },
            onDelete = {},
            emptying = { null },
        )

    private fun mail(): MailMessage {
        val inbox = fixtures.invoice.location
        return fixtures.invoice.copy(
            id = "budget",
            emailId = "budget",
            sender = fixtures.alex,
            to = listOf(mara),
            subject = "Budget for the trade fair",
            body = "Hi Mara,\n\nHere is the budget for the trade fair. Can you sign it off by Friday?\n\nAlex",
            received = ReceivedAt("2026-10-30", "10:00"),
            location =
                inbox.copy(mailboxId = "se", mailboxIds = setOf("se"), mailboxRole = MailboxRole.Sent),
        )
    }

    private fun open(
        reminder: Reminder,
        theme: ThemeBase = ThemeBase.Otus,
    ) {
        runBlocking { reminders.set(reminder) }
        compose.showRead(mail(), fixtures.actions(cleanup = inSent), context(), cameFrom = emptySet(), palette(theme))
        compose.onNodeWithContentDescription("Follow up", substring = true).assertExists()
    }

    private fun context(): ReadContext =
        fixtures.read(listOf(mail()), own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address)))) {
            display = ReadDisplay(display.showQuotes, display.zen, display.setZen, today = { LocalDate(2026, 11, 6) })
            services =
                ReadServices(
                    services.newsletters,
                    services.headers,
                    services.edits,
                    services.person,
                    services.files,
                    services.categories,
                    services.sender,
                    reminders = reminders,
                )
        }

    private fun strips() = compose.onAllNodesWithText("No reply yet").fetchSemanticsNodes().size

    private fun shot(
        name: String,
        theme: ThemeBase = ThemeBase.Otus,
    ) {
        open(returned, theme)
        compose.onNodeWithText("No reply yet").assertIsDisplayed()
        compose.onNodeWithText("Sent a week ago").assertIsDisplayed()
        compose.screenshot("read/no_reply_page$name")
    }

    @Test fun page() = shot("")

    @Test fun pageLight() = shot("_light", ThemeBase.Light)

    @Test fun pageBlack() = shot("_black", ThemeBase.Black)

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi", fontScale = 2f)
    fun pageLargeText() = shot("_large_text")

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h780dp-xxhdpi")
    fun pageRtl() = shot("_rtl")

    @Test
    fun theStripStaysWhenTheMailWasOpenedAndGoesWhenSomebodyReplies() {
        open(returned)
        val opened = checkNotNull(returned.back).copy(opened = true)
        runBlocking { reminders.change(returned.mail) { it.copy(back = opened) } }
        compose.waitForIdle()
        assertEquals(1, strips())
        runBlocking { reminders.change(returned.mail) { null } }
        compose.waitFor { strips() == 0 }
    }

    @Test
    fun aMailThatStillWaitsHasNoStrip() {
        open(waiting)
        assertEquals(0, strips())
    }

    private companion object {
        val SENT = LocalDateTime(2026, 10, 30, 10, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

        fun millis(day: Int) =
            LocalDateTime(2026, 11, day, 9, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }
}
