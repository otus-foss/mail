package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.SearchField
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.testing.conversationOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which email of a conversation a search shows: the device's newest, or the older one the server found. */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedFoundRowTest {
    private val source = GatedSource()
    private val reply = feedMessage("reply").copy(conversation = conversationOf(emptyList()), body = "Thanks")

    @Test
    fun aSearchInTheTextShowsTheOlderEmailThatHoldsTheWord() =
        foundRowTest {
            val inBody = InboxSearch(query = "orchard", field = SearchField.Body)
            val feed = searching(inBody, found = reply.copy(id = "older", body = "The orchard"))
            assertEquals(listOf("older"), feed.shown(inBody))
        }

    @Test
    fun aChangedSenderShowsTheReplyTheDeviceHoldsAgain() =
        foundRowTest {
            val older = reply.copy(id = "older", sender = MailSender("Grace", "grace@example.org"))
            val feed = searching(InboxSearch(senders = setOf("grace@example.org")), found = older)
            val fromAda = InboxSearch(senders = setOf("ada@example.org"))
            // The server does not answer for Ada, as when offline.
            feed.show(MailScope.AllMail, fromAda)
            answerDeviceRead()
            assertEquals(listOf("reply"), feed.shown(fromAda))
        }

    private fun foundRowTest(test: suspend TestScope.() -> Unit) =
        runTest {
            try {
                test()
            } finally {
                source.answerRest()
            }
        }

    /** A search of all mail for [search], with the reply on the device and [found] on the server. */
    private fun TestScope.searching(
        search: InboxSearch,
        found: MailMessage,
    ): InboxFeedState {
        val feed = InboxFeedState(source, this)
        feed.show(MailScope.AllMail, search)
        answerDeviceRead()
        advanceTimeBy(TYPING_PAUSE_MILLIS)
        runCurrent()
        source.searches.last().complete(InboxSnapshot(listOf(found)))
        runCurrent()
        return feed
    }

    private fun TestScope.answerDeviceRead() {
        runCurrent()
        source.cachedReads.last().complete(InboxSnapshot(listOf(reply)))
        runCurrent()
    }

    private fun InboxFeedState.shown(search: InboxSearch) =
        SearchableMail(messages).matching(search, found = found).map { it.id }
}
