package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.testing.conversationOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which row a tapped notification opens. */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationListingTest {
    /** The Inbox lists the mail Grace wrote. The one Ada sent in the same conversation is in Sent. */
    private val row =
        feedMessage("received").let {
            it.copy(
                emailId = "received",
                location = it.location.copy(accountId = "ada"),
                conversation = conversationOf(listOf(ThreadMember("received", setOf("i")))),
            )
        }
    private val unanswered =
        Reminder("ada", "sent", atMillis = 2, setMillis = 1, threadId = "t1", back = ReminderReturn(2, inInbox = false))

    private fun TestScope.opened(
        emailId: String,
        reminder: Reminder? = null,
    ): MailMessage? {
        val feed = InboxFeedState(mailSourceOf { InboxSnapshot(listOf(row)) }, backgroundScope)
        val opened = async { feed.openListing("ada", emailId, reminder) { false } }
        runCurrent()
        // Outside a composition nothing tells snapshotFlow that the feed loaded.
        Snapshot.sendApplyNotifications()
        runCurrent()
        return opened.getCompleted()
    }

    @Test
    fun mailThatCameBackWithoutAReplyOpensItsConversation() = runTest { assertEquals(row, opened("sent", unanswered)) }

    @Test
    fun mailOfAnotherConversationIsNotTakenForIt() =
        runTest {
            assertEquals(null, opened("sent"))
            assertEquals(null, opened("sent", unanswered.copy(threadId = "t2")))
            assertEquals(null, opened("sent", unanswered.copy(loginId = "bo")))
        }

    @Test
    fun aListedMailOpensWithoutAReminder() = runTest { assertEquals(row, opened("received")) }
}
