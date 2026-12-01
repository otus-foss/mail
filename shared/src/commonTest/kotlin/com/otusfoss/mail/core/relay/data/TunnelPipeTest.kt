package com.otusfoss.mail.core.relay.data

import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.io.readByteArray
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TunnelPipeTest {
    private val handshake = byteArrayOf(0x16, 0x03, 0x01)
    private val payload = ByteArray(5_000) { it.toByte() }

    private fun tunnel(connection: ScriptedConnection) = TunnelAttempt.Opened(connection, ByteReader(connection::read))

    private fun client(
        bytes: ByteArray,
        ends: Boolean,
    ) = ByteReader(LocalClient(bytes, ends)::read)

    @Test
    fun theRelaysEndReachesTheClientAfterAllItsBytes() =
        runTest {
            val relay = ScriptedConnection(payload, pieceBytes = 1_000)
            val output = ByteChannel()

            pipe(client(handshake, ends = false), output, tunnel(relay), maxBytes = 1L shl 20, drainMillis = 1_000)

            assertContentEquals(payload, output.readBuffer().readByteArray())
            assertTrue(output.isClosedForRead)
            assertContentEquals(handshake, relay.sentBytes)
        }

    @Test
    fun theClientsEndLetsTheRelayFinish() =
        runTest {
            val relay = ScriptedConnection(payload, pieceBytes = 1_000, pauseMillis = 100)
            val output = ByteChannel()

            pipe(client(handshake, ends = true), output, tunnel(relay), maxBytes = 1L shl 20, drainMillis = 10_000)

            assertContentEquals(payload, output.readBuffer().readByteArray())
        }

    @Test
    fun aClientThatDoesNotStartWithTlsStopsBothWays() =
        runTest {
            val relay = ScriptedConnection(payload, pieceBytes = 1_000, pauseMillis = 100)
            val output = ByteChannel()

            pipe(
                client("GET / HTTP/1.1\r\n\r\n".encodeToByteArray(), ends = false),
                output,
                tunnel(relay),
                1L shl 20,
                10_000,
            )
            output.flushAndClose()

            assertEquals(0, relay.sentBytes.size)
            assertTrue(output.readBuffer().readByteArray().size < payload.size)
        }

    @Test
    fun tooManyBytesStopBothWays() =
        runTest {
            val relay = ScriptedConnection(payload, pieceBytes = 1_000)
            val output = ByteChannel()

            pipe(client(handshake, ends = false), output, tunnel(relay), maxBytes = 2_000, drainMillis = 10_000)
            output.flushAndClose()

            assertEquals(2_000, output.readBuffer().readByteArray().size)
        }
}

/** A local client that sends [bytes] and then ends its side when [ends], or keeps it open. */
private class LocalClient(
    private val bytes: ByteArray,
    private val ends: Boolean,
) {
    private var sent = false

    suspend fun read(buffer: ByteArray): Int {
        if (sent) return if (ends) -1 else awaitCancellation()
        sent = true
        bytes.copyInto(buffer)
        return bytes.size
    }
}
