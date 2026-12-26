package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.movePatch
import com.otusfoss.mail.core.messages.domain.EmailChangeStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.boxes
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.milliseconds

/** A change queue whose server answers after [ROUND_TRIP] of the test's virtual time, and what it wrote and sent. */
internal class QueueScene(
    test: TestScope,
    mails: Int = 3,
    session: String = STALWART_SESSION,
) {
    val server = FakeMailServer(MAILBOXES, (1..mails).joinToString { emailAt("m$it", hour = 10) })
    val logins = adaLogins()
    val cache = InMemoryMailCache()
    val saved = CountedStore()
    private val dispatcher = StandardTestDispatcher(test.testScheduler)

    /** Whether the server still takes each request, but its answer never arrives. */
    var answersLost = false
    private val api: suspend (String) -> String = { body ->
        delay(ROUND_TRIP)
        val answer = server.answer(body)
        if (answersLost) throw IOException("The connection dropped before the answer")
        answer
    }
    private val client = JmapClient(stalwartLike(session, files = emptyMap(), api, dispatcher))

    // Saved logins are read on the test's dispatcher too, or virtual time would run on without them.
    private val connections = JmapConnections(client, logins, dispatcher)
    val queue = restarted()

    /** The queue as a new process builds it, from what the device saved. */
    fun restarted() = EmailChangeQueue(connections, cache, DeviceStore(saved, EmailChangeStore), io = dispatcher)

    fun CoroutineScope.archive(vararg ids: String) = change(ids, ARCHIVE)

    fun CoroutineScope.undo(vararg ids: String) = change(ids, UNDO)

    fun CoroutineScope.change(
        ids: Array<out String>,
        patch: JsonObject,
    ) = async { queue.update(ADA_LOGIN.id, ids.associateWith { patch }) }

    fun folders(id: String): Set<String> = checkNotNull(server.email(id)).boxes

    class CountedStore : InMemoryStringMapStore() {
        var writes = 0

        override fun write(values: Map<String, String>) {
            writes++
            super.write(values)
        }
    }

    companion object {
        val ROUND_TRIP = 300.milliseconds
        val ARCHIVE = movePatch(setOf("a"), "z")
        val UNDO = movePatch(setOf("z"), "a")
        private const val MAILBOXES =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "z", "name": "Archive", "role": "archive"}"""
    }
}
