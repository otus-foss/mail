package com.otusfoss.mail.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CLIENTS = 8
private const val REQUESTS = 100
private const val BODY = """{"methodCalls": [["Mailbox/get", {}, "0"]]}"""

class FakeMailServerTest {
    /** A lost call would let a test that counts requests pass or fail by chance. */
    @Test
    fun requestsThatComeAtOnceAreAllRecorded() =
        runTest {
            val server = FakeMailServer("""{"id": "a", "role": "inbox"}""")
            val ids = List(CLIENTS * REQUESTS) { "m$it" }

            withContext(Dispatchers.Default) {
                ids.chunked(REQUESTS).forEach { own ->
                    launch {
                        own.forEach {
                            server.answer(BODY)
                            server.add(emailAt(it, 9))
                        }
                    }
                }
            }

            assertEquals(ids.size, server.bodies.size)
            assertEquals(ids.size, server.calls("Mailbox/get").size)
            assertEquals(emptyList(), ids.filter { server.email(it) == null })
        }
}
