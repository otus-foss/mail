package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.seen
import com.otusfoss.mail.testing.stalwartAnswering
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Changes wait while the whole server fails or is busy, instead of leaving the queue unseen. */
class EmailChangeQueueOutageTest {
    private val store = adaLogins()
    private val cache = InMemoryMailCache()
    private val read = JsonObject(mapOf("keywords/\$seen" to JsonPrimitive(true)))

    @Test
    fun aServerThatFailsEveryCallKeepsTheChangesWaiting() = runTest { assertOutageKeepsChanges(SERVER_FAIL) }

    @Test
    fun aCaptivePortalPageKeepsTheChangesWaiting() =
        runTest { assertOutageKeepsChanges("<html>Sign in to the Wi-Fi</html>") }

    @Test
    fun aConcurrencyLimitAnswerKeepsTheChangeWaiting() =
        runTest {
            val server = FakeMailServer(INBOX, emailAt("m1", 10))
            var limited = true
            val engine =
                stalwartAnswering { body ->
                    val refused = limited && "Email/set" in body
                    if (refused) HttpStatusCode.BadRequest to LIMIT else HttpStatusCode.OK to server.answer(body)
                }
            val queue = EmailChangeQueue(JmapConnections(JmapClient(engine), store), cache, store = null)

            val shown = queue.update(ADA_LOGIN.id, mapOf("m1" to read))
            limited = false
            queue.flushAll()

            assertEquals(setOf("m1"), shown, "The mark counts as made")
            assertTrue(server.seen("m1"), "The mark goes once the server has room")
        }

    /** Every `Email/set` gets [outage] for three sends; then the server works again. */
    private suspend fun assertOutageKeepsChanges(outage: String) {
        val server = FakeMailServer(INBOX, "${emailAt("m1", 10)}, ${emailAt("m2", 10)}, ${emailAt("m3", 10)}")
        var answer: String? = outage
        val connections =
            adaConnections(store = store) { body ->
                answer?.takeIf { "Email/set" in body } ?: server.answer(body)
            }
        val queue = EmailChangeQueue(connections, cache, store = null)

        val shown = queue.update(ADA_LOGIN.id, mapOf("m1" to read, "m2" to read, "m3" to read))
        queue.flushAll()
        queue.flushAll()
        answer = null
        queue.flushAll()

        assertEquals(setOf("m1", "m2", "m3"), shown, "All three marks counted as made")
        assertTrue(server.seen("m3"), "The third mark arrives once the server works")
        assertEquals("ran", queue.afterSending(ADA_LOGIN.id) { "ran" }, "Nothing waits any more")
        assertTrue(server.seen("m1"), "The first mark waited for the server")
        assertTrue(server.seen("m2"), "The second mark waited too")
    }

    private companion object {
        const val INBOX = """{"id": "a", "name": "Inbox", "role": "inbox"}"""
        const val SERVER_FAIL = """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}"""
        const val LIMIT =
            """{"type": "urn:ietf:params:jmap:error:limit", "limit": "maxConcurrentRequests", "status": 400}"""
    }
}
