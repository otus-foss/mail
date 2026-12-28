package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.read.data.JmapConversationMessages
import com.otusfoss.mail.feature.read.domain.ConversationPages
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.connections
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A row the server gave without its thread has no copy among the thread emails, and a later sync
 * does not add one. The row's own copy answers for it, in the list and offline in the Read view.
 */
class RowWithoutMemberTest {
    private val store = adaLogins()

    private class Device(
        val row: MailMessage,
        val offline: ConversationPages?,
        val memberIds: Set<String>,
    )

    /** What a device shows offline that took in a new mail while [refused], and then lost its state. */
    private suspend fun device(refused: Set<String>): Device {
        val cache = InMemoryMailCache()
        val server = FakeMailServer(INBOX_AND_RECEIPTS, listOf(FIRST, SENT).joinToString())
        val source = server.source(store, cache)
        val list = suspend { source.messages(MailScope.Inbox, MailQuery()).messages }
        list()
        server.add(NEWEST)
        server.refused = refused
        list()
        server.refused = emptySet()
        server.forgotStates = true
        server.update("newest") {
            JsonObject(it + ("keywords" to JsonObject(mapOf("\$flagged" to JsonPrimitive(true)))))
        }
        val row = list().single()
        server.down = true
        val pages =
            JmapConversationMessages(server.connections(store), cache, Mailboxes(cache), zone = { TimeZone.UTC })
        return Device(row, pages.load(row), cache.ids(ADA_LOGIN.id, CacheKind.Member))
    }

    @Test
    fun theConversationShowsTheSameOffline() =
        runTest {
            val whole = device(refused = emptySet())
            val lacking = device(refused = setOf("Thread/get"))
            assertEquals(whole.row, lacking.row)
            assertEquals(3, lacking.row.conversation!!.messageCount)
            assertEquals(whole.offline, lacking.offline)
            assertEquals(listOf("newest"), lacking.offline!!.pages.map { it.emailId })
            assertEquals(setOf("newest"), whole.memberIds - lacking.memberIds, "Only the row's second copy is missing")
        }

    private companion object {
        val FIRST = emailAt("first", 8).replace("t-first", "t")
        val SENT = emailAt("sent", 9, "r").replace("t-sent", "t")
        val NEWEST = emailAt("newest", 10).replace("t-newest", "t")
    }
}
