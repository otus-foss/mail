package com.otusfoss.mail.core.relay.data

import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException

/**
 * Copies bytes both ways between a local client and an open relay tunnel. When the relay's side ends
 * cleanly, the client gets everything it sent and then an end of stream; when the client's side ends
 * cleanly, the relay's side may still finish within [drainMillis]. An error, more than [maxBytes] in
 * one direction, or a first client byte that does not start a TLS handshake record (as the relay
 * also demands, so no plain-text request ever enters a tunnel) stops both directions at once.
 */
internal suspend fun pipe(
    client: ByteReader,
    clientOutput: ByteWriteChannel,
    tunnel: TunnelAttempt.Opened,
    maxBytes: Long,
    drainMillis: Long,
) {
    coroutineScope {
        val upstream =
            async {
                copy(client, maxBytes, firstByte = TLS_HANDSHAKE_RECORD) { bytes, count ->
                    tunnel.connection.write(bytes, offset = 0, length = count)
                }
            }
        val downstream =
            async {
                val clean =
                    copy(tunnel.reader, maxBytes, firstByte = null) { bytes, count ->
                        clientOutput.writeFully(bytes, startIndex = 0, endIndex = count)
                        clientOutput.flush()
                    }
                clean && clientOutput.finish()
            }
        val (clean, other) =
            select {
                upstream.onAwait { it to downstream }
                downstream.onAwait { it to upstream }
            }
        if (clean) withTimeoutOrNull(drainMillis) { other.await() }
        coroutineContext.cancelChildren()
    }
}

/**
 * Copies until the end of [from], and returns true then; false after an error, too many bytes, or a
 * wrong first byte.
 */
private suspend fun copy(
    from: ByteReader,
    maxBytes: Long,
    firstByte: Byte?,
    write: suspend (ByteArray, Int) -> Unit,
): Boolean {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    return try {
        var count = from.read(buffer)
        val wrongStart = firstByte != null && count > 0 && buffer[0] != firstByte
        var total = 0L
        while (!wrongStart && count >= 0 && total + count <= maxBytes) {
            write(buffer, count)
            total += count
            count = from.read(buffer)
        }
        count < 0
    } catch (expected: IOException) {
        false
    }
}

/** Sends what is buffered and then an end of stream; false when the client already left. */
private suspend fun ByteWriteChannel.finish(): Boolean =
    try {
        flushAndClose()
        true
    } catch (expected: IOException) {
        false
    }

private const val COPY_BUFFER_BYTES = 16 * 1024
private const val TLS_HANDSHAKE_RECORD: Byte = 0x16
