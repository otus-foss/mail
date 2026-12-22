package com.otusfoss.mail.core.reminders.presentation

import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.conversationOf
import com.otusfoss.mail.testing.mailMessage
import com.otusfoss.mail.testing.noReplyReminder
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class ReminderChoiceTest {
    private val reminders = DeviceReminders(store = null)
    private val monday = LocalDateTime(2026, 10, 19, 8, 0)
    private val lunch = message("m1")

    @Test
    fun choosingAgainMovesTheOneReminder() =
        runTest {
            val choice = choice()
            choice.remind(listOf(lunch), monday)
            choice.remind(listOf(lunch), monday)
            assertEquals(monday, choice.chosen(listOf(lunch), all()))

            val later = LocalDateTime(2026, 10, 20, 8, 0)
            choice.remind(listOf(lunch), later)
            assertEquals(listOf(Instant.parse("2026-10-20T08:00:00Z")), all().map { it.at })
        }

    @Test
    fun aConversationHasOneReminderWhicheverEmailItsRowShows() =
        runTest {
            val choice = choice()
            val first = lunch.copy(conversation = conversationOf(emptyList()))
            choice.remind(listOf(first), monday)
            choice.remind(listOf(message("m2").copy(conversation = first.conversation)), monday)
            assertEquals(listOf("m2"), all().map { it.emailId })
        }

    @Test
    fun waitingForAReplyIsTheSentMailsOwnReminder() =
        runTest {
            val choice = choice()
            val conversation = conversationOf(listOf(ThreadMember("s1", emptySet(), "s")))
            val row = lunch.copy(conversation = conversation)
            val waiting = noReplyReminder("s1", Instant.parse("2026-10-25T08:00:00Z"))
            reminders.set(waiting)

            assertNull(choice.chosen(listOf(row), all()))
            choice.remind(listOf(row), monday)
            choice.remind(listOf(row), at = null)
            assertEquals(listOf(waiting), all().toList())

            choice.remind(listOf(message("s1")), at = null)
            assertEquals(emptyList(), all().toList())
        }

    @Test
    fun removingTakesTheReminderBack() =
        runTest {
            val choice = choice()
            choice.remind(listOf(lunch), monday)
            choice.remind(listOf(lunch), at = null)
            assertEquals(emptyList(), all())
        }

    @Test
    fun severalMessagesShowATimeOnlyWhenTheyShareIt() =
        runTest {
            val choice = choice()
            val both = listOf(lunch, message("m2"))
            choice.remind(listOf(lunch), monday)
            assertNull(choice.chosen(both, all()))
            choice.remind(both, monday)
            assertEquals(monday, choice.chosen(both, all()))
        }

    @Test
    fun aDraftIsSavedFirstAndItsStoredCopyComesBack() =
        runTest {
            val choice = choice()
            val stored = MessageKey(ADA_LOGIN.id, "draft1")
            choice.remindDraft({ use -> use(stored) }, monday)
            assertEquals(listOf("draft1" to true), all().map { it.emailId to it.draft })

            choice.remindDraft({ use -> use(stored) }, at = null)
            assertEquals(emptyList(), all())
        }

    @Test
    fun aDraftThatCannotBeSavedGetsNoReminder() =
        runTest {
            choice().remindDraft({}, monday)
            assertEquals(emptyList(), all())
        }

    private suspend fun all() = reminders.load().values.toList()

    private fun TestScope.choice() =
        ReminderChoice(reminders, this, { Instant.parse("2026-10-18T08:00:00Z") }) { TimeZone.UTC }

    private fun message(id: String) = mailMessage(id, location = ADA_INBOX.copy(accountId = ADA_LOGIN.id), emailId = id)
}
