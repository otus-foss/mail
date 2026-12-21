package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.connections
import com.otusfoss.mail.testing.emailWriter
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConversationMuteTest {
    private val server = FakeMailServer(MAILBOXES, THREAD)
    private val connections = server.connections(adaLogins())
    private val cache = InMemoryMailCache()
    private val queue = EmailChangeQueue(connections, cache, store = null)
    private val mute = emailWriter(connections, cache, queue)

    private val row =
        mailMessage("ada/r2", subject = "Plans", received = ReceivedAt("2026-10-03", "09:00"), emailId = "r2")

    @Test
    fun mutingMarksEveryEmailOfTheThreadAndUnmutingClearsIt() =
        runTest {
            assertFalse(mute.isMuted(row))
            assertTrue(mute.setMuted(row, muted = true))
            val patched =
                server
                    .calls("Email/set")
                    .single()
                    .getValue("update")
                    .jsonObject
            assertEquals(setOf("r1", "r2", "s1"), patched.keys, "Emails outside the row's folder are muted too")
            assertTrue(patched.values.all { "keywords/${'$'}muted" in it.jsonObject })
            assertTrue(mute.isMuted(row))
            assertTrue(mute.setMuted(row, muted = false))
            assertFalse(mute.isMuted(row))
        }

    @Test
    fun anOfflineMuteWaitsForTheServerAndMarksTheRowsEmails() =
        runTest {
            server.down = true
            assertTrue(mute.setMuted(row, muted = true), "The mute waits for the server")
            server.down = false
            assertFalse(queue.flushAll())
            val patched =
                server
                    .calls("Email/set")
                    .single()
                    .getValue("update")
                    .jsonObject
            assertEquals(setOf("r2"), patched.keys, "Offline, the row's own emails stand for the thread")
        }

    private companion object {
        const val MAILBOXES = """{"id": "a", "name": "Inbox", "role": "inbox"},
            {"id": "s", "name": "Sent", "role": "sent"}"""

        const val THREAD = """
            {"id": "r1", "threadId": "t1", "mailboxIds": {"a": true}, "keywords": {},
             "receivedAt": "2026-10-01T09:00:00Z"},
            {"id": "r2", "threadId": "t1", "mailboxIds": {"a": true}, "keywords": {},
             "receivedAt": "2026-10-03T09:00:00Z"},
            {"id": "s1", "threadId": "t1", "mailboxIds": {"s": true}, "keywords": {},
             "receivedAt": "2026-10-04T09:00:00Z"}"""
    }
}
