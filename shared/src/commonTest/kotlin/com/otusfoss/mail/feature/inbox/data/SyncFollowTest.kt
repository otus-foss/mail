package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.mailSource
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A refresh follows what changed in the mailboxes and lists instead of reading them again. */
class SyncFollowTest {
    private val store = adaLogins()
    private val cache = InMemoryMailCache()
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, emailAt("m1", 10) + ", " + emailAt("m2", 9))
    private val source = server.source(store, cache)

    private suspend fun loaded() = source.messages(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

    @Test
    fun aRefreshAsksForMailboxChangesInsteadOfEveryMailbox() =
        runTest {
            loaded()
            val calls = server.calls.size
            loaded()
            val later = server.calls.drop(calls)
            assertTrue(later.any { it.first == "Mailbox/changes" })
            assertTrue(
                later.filter { it.first == "Mailbox/get" }.all { "ids" in it.second },
                "Only what changed is read",
            )
        }

    @Test
    fun aListTheServerCanFollowSplicesInNewMail() =
        runTest {
            server.followsQueries = true
            assertEquals(listOf("m1", "m2"), loaded())
            server.add(emailAt("m3", 11))
            val calls = server.calls.size
            assertEquals(listOf("m3", "m1", "m2"), loaded())
            val later = server.calls.drop(calls).map { it.first }
            assertTrue("Email/queryChanges" in later)
            assertTrue("Email/query" !in later, "The list is not read again")
        }

    @Test
    fun aListWithMoreChangesThanTheServerSendsIsReadAgain() =
        runTest {
            server.followsQueries = true
            // A list shorter than its first page is read again anyway.
            (1..60).forEach { server.add(emailAt("o$it", 10)) }
            loaded()
            (1..300).forEach { server.add(emailAt("n$it", 11)) }
            val shown = loaded()
            assertEquals(server.listed("a").take(shown.size), shown, "The newest mail, without a gap")
        }

    @Test
    fun aListTheServerCannotFollowIsReadAgain() =
        runTest {
            loaded()
            server.add(emailAt("m3", 11))
            val calls = server.calls.size
            assertEquals(listOf("m3", "m1", "m2"), loaded())
            assertTrue(server.calls.drop(calls).none { it.first == "Email/queryChanges" })
        }

    @Test
    fun aServerUnavailableForChangesKeepsTheSavedMail() =
        runTest {
            server.followsQueries = true
            val saved = loaded()
            server.add(emailAt("m3", 11))
            server.refusalType = "serverUnavailable"
            listOf("Email/changes", "Email/queryChanges").forEach { method ->
                server.refused = setOf(method)
                val failed = source.messages(MailScope.Inbox, MailQuery())
                assertEquals(MailFailure.ServerProblem, failed.unavailable.single().reason, method)
                assertEquals(saved, failed.messages.map { it.emailId }, method)
            }
            server.refused = emptySet()
            assertEquals(listOf("m3", "m1", "m2"), loaded())
            assertEquals(listOf("m3"), server.fetchedIds().last(), "The saved mail is not read again")
        }

    @Test
    fun aServerUnavailableForALaterPageOfChangesKeepsTheSavedMail() =
        runTest {
            var paged = false
            val connections =
                adaConnections(STALWART_SESSION, store) { body ->
                    // The next page of changes is the one request that asks for nothing else.
                    if (paged && "Mailbox/" !in body) server.refused = setOf("Email/changes")
                    server.answer(body).let { if (paged) it.replace(NO_MORE_CHANGES, MORE_CHANGES) else it }
                }
            val source = mailSource(connections, cache)
            source.messages(MailScope.Inbox, MailQuery())
            paged = true
            server.refusalType = "serverUnavailable"
            val failed = source.messages(MailScope.Inbox, MailQuery())
            assertEquals(MailFailure.ServerProblem, failed.unavailable.single().reason)
        }

    @Test
    fun aScheduledListFollowsEachEmailApart() =
        runTest {
            val scheduled = """, {"id": "sc", "name": "Scheduled", "role": "scheduled"}"""
            val replies = scheduledReply("s1", 10) + ", " + scheduledReply("s2", 9)
            val server = FakeMailServer(INBOX_AND_RECEIPTS + scheduled, replies)
            server.followsQueries = true
            val source = server.source(store, cache)
            val scope = MailScope.Role(MailboxRole.Scheduled)
            val listed = suspend { source.messages(scope, MailQuery()).messages.map { it.emailId } }
            assertEquals(listOf("s1", "s2"), listed())
            server.add(scheduledReply("s3", 11))
            val calls = server.calls.size
            assertEquals(listOf("s3", "s1", "s2"), listed())
            val followed = server.calls.drop(calls).single { it.first == "Email/queryChanges" }
            assertEquals("false", followed.second.getValue("collapseThreads").toString())
        }

    @Test
    fun anAccountThatNeverLoadedHasNoTimeItLastMatchedTheServer() =
        runTest {
            server.down = true
            val unavailable = source.messages(MailScope.Inbox, MailQuery()).unavailable.single()
            assertNull(unavailable.syncedAt, "Never synced yet")
        }

    private companion object {
        const val NO_MORE_CHANGES = """"hasMoreChanges":false"""
        const val MORE_CHANGES = """"hasMoreChanges":true"""

        /** A reply in Scheduled, in one thread with the other replies. */
        fun scheduledReply(
            id: String,
            hour: Int,
        ) = emailAt(id, hour).replace("t-$id", "t-replies").replace("\"a\": true", "\"sc\": true")
    }
}
