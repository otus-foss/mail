package com.otusfoss.mail.core.relay.data

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ByteReaderTest {
    private fun reader(text: String) = ByteReader(ScriptedConnection(text.encodeToByteArray())::read)

    @Test
    fun aLineMayFillItsLimitExactly() =
        runTest {
            assertEquals("abc", reader("abc\r\n").readLine(maxBytes = 3))
            assertFailsWith<MalformedHttp> { reader("abcd\r\n").readLine(maxBytes = 3) }
        }

    @Test
    fun aHeadMayFillItsLimitExactlyWithItsLineEnds() =
        runTest {
            val head = "HTTP/1.1 200 OK\r\nA: b\r\n\r\n"
            assertEquals(head.length, reader(head).readHead(maxBytes = head.length).byteCount)
            assertFailsWith<MalformedHttp> { reader(head).readHead(maxBytes = head.length - 1) }
        }
}
