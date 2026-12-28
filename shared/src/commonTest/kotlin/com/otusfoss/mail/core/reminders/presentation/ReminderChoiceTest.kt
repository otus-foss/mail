package com.otusfoss.mail.core.reminders.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.conversationOf
import com.otusfoss.mail.testing.mailMessage
import com.otusfoss.mail.testing.noReplyReminder
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderChoiceTest {
    private val reminders = DeviceReminders(store = null)
    private val monday = LocalDateTime(2026, 10, 19, 8, 0)
    private val lunch = message("m1")
    private val toasts = ToastState()
    private val dates = DateFormatter(DateFormatPreference.MonthDayYearSlashes)
    private var now = Instant.parse("2026-10-18T08:00:00Z")
    private val putAway = mutableListOf<MessageKey>()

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
    fun aTimeInTheRepeatedHourIsSetAheadNotAnHourAgo() =
        runTest {
            now = Instant.parse("2026-10-25T01:10:00Z")
            val choice = ReminderChoice(reminders, this, toasts, { dates }, { now }) { TimeZone.of("Europe/Zurich") }

            choice.remind(listOf(lunch), LocalDateTime(2026, 10, 25, 2, 15))

            assertEquals(listOf(Instant.parse("2026-10-25T01:15:00Z")), all().map { it.at })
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
    fun aRowShowsTheTimeSetOnAnotherMailOfItsConversation() =
        runTest {
            val choice = choice()
            val row = message("m2").copy(conversation = conversationOf(listOf(member("m2"), member("m1"))))
            choice.remind(listOf(lunch), monday)
            assertEquals(monday, choice.chosen(listOf(row), all()))
        }

    @Test
    fun aReminderThatCameBackIsNoLongerChosen() =
        runTest {
            val choice = choice()
            choice.remind(listOf(lunch), monday)
            reminders.change(MessageKey(ADA_LOGIN.id, "m1")) { it.copy(back = ReminderReturn(0, inInbox = true)) }
            assertNull(choice.chosen(listOf(lunch), all()))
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
    fun removingAReplyCheckLeavesTheReminderOfItsConversation() =
        runTest {
            val choice = choice()
            val conversation = conversationOf(listOf(member("m1"), member("s1")))
            val check = noReplyReminder("s1", Instant.parse("2026-10-22T08:00:00Z"))
            reminders.set(check)
            choice.remind(listOf(lunch.copy(conversation = conversation)), monday)
            val sent = message("s1").copy(conversation = conversation)

            assertEquals(LocalDateTime(2026, 10, 22, 8, 0), choice.chosen(listOf(sent), all()))
            choice.remind(listOf(sent), at = null)

            assertEquals(listOf("m1"), all().map { it.emailId })
        }

    @Test
    fun aChosenTimeEndsTheAlertsOfTheWholeConversation() =
        runTest {
            val row = lunch.copy(conversation = conversationOf(listOf(member("m2"), member("m1"))))
            choice().remind(listOf(row), monday)
            assertEquals(setOf("m1", "m2"), putAway.map { it.emailId }.toSet())
            putAway.clear()

            choice().remind(listOf(row), at = null)

            assertEquals(emptyList(), putAway)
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
    fun theSheetShowsTheTimeOfADraftThatGotANewIdSinceItsSave() =
        runTest {
            val choice = choice()
            val uploaded = MessageKey(ADA_LOGIN.id, "s1")
            choice.remindDraft({ use -> use(uploaded) }, monday)

            choice.choose(stored = { MessageKey(ADA_LOGIN.id, "device") }, withSaved = { use -> use(uploaded) })
            runCurrent()

            assertEquals(monday, choice.request?.chosen?.invoke(all()))
        }

    @Test
    fun aDraftThatCannotBeSavedGetsNoReminder() =
        runTest {
            choice().remindDraft({}, monday)
            assertEquals(emptyList(), all())
            assertEquals(emptyList(), toasts.messages)
        }

    @Test
    fun undoTakesTheReminderBack() =
        runTest {
            choice().remind(listOf(lunch, message("m2")), monday)
            assertEquals("Reminds you tomorrow, 8:00", toasts.messages.single().text)
            undo()
            assertEquals(emptyList(), all())
        }

    @Test
    fun undoBringsTheReplacedTimeBack() =
        runTest {
            val choice = choice()
            choice.remind(listOf(lunch), monday)
            val before = all()
            now += 1.minutes
            choice.remind(listOf(lunch), LocalDateTime(2026, 10, 20, 8, 0))
            assertEquals("Reminds you on Tue Oct 20, 8:00", toasts.messages.single().text)
            undo()
            assertEquals(before, all())
        }

    @Test
    fun undoReachesTheReminderThatTwoEmailsOfOneConversationReplaced() =
        runTest {
            val choice = choice()
            val first = lunch.copy(conversation = conversationOf(emptyList()))
            val second = message("m2").copy(conversation = first.conversation)
            choice.remind(listOf(first), monday)
            val before = all()
            now += 1.minutes
            choice.remind(listOf(first, second), LocalDateTime(2026, 10, 20, 8, 0))
            undo()
            assertEquals(before, all())
        }

    @Test
    fun undoLeavesMailAloneWhoseReminderIsGone() =
        runTest {
            val choice = choice()
            choice.remind(listOf(lunch), monday)
            now += 1.minutes
            choice.remind(listOf(lunch), LocalDateTime(2026, 10, 20, 8, 0))
            reminders.drop(MessageKey(ADA_LOGIN.id, "m1"))
            undo()
            assertEquals(emptyList(), all())
        }

    @Test
    fun undoFollowsADraftToItsNextCopy() =
        runTest {
            val choice = choice()
            val stored = MessageKey(ADA_LOGIN.id, "draft1")
            val next = stored.copy(emailId = "draft2")
            choice.remindDraft({ use -> use(stored) }, monday)
            now += 1.minutes
            choice.remindDraft({ use -> use(stored) }, LocalDateTime(2026, 10, 20, 8, 0))
            reminders.moved(stored, next)
            undo()
            assertEquals(listOf("draft2" to Instant.parse("2026-10-19T08:00:00Z")), all().map { it.emailId to it.at })
        }

    @Test
    fun aSentDraftNeitherShowsNorGetsBackItsDraftsTime() =
        runTest {
            val choice = choice()
            reminders.set(reminder("m1", now + 1.minutes).copy(draft = true))
            assertNull(choice.chosen(listOf(lunch), all()))

            choice.remind(listOf(lunch), monday)
            assertEquals(monday, choice.chosen(listOf(lunch), all()))
            undo()
            assertEquals(emptyList(), all())
        }

    @Test
    fun removingAReminderSaysNothing() =
        runTest {
            reminders.set(reminder("m1", now))
            choice().remind(listOf(lunch), at = null)
            choice().remindDraft({ use -> use(MessageKey(ADA_LOGIN.id, "draft1")) }, at = null)
            assertEquals(emptyList(), toasts.messages)
        }

    /** Taps Undo in the newest toast. */
    private fun TestScope.undo() {
        toasts.messages
            .last()
            .action
            ?.onClick
            ?.invoke()
        runCurrent()
    }

    private suspend fun all() = reminders.load().values.toList()

    private fun member(id: String) = ThreadMember(id, setOf(ADA_INBOX.mailboxId), ADA_INBOX.mailboxId)

    private fun TestScope.choice() =
        ReminderChoice(reminders, this, toasts, { dates }, { now }, { putAway += it }) { TimeZone.UTC }

    private fun message(id: String) = mailMessage(id, location = ADA_INBOX.copy(accountId = ADA_LOGIN.id), emailId = id)
}
