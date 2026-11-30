package com.otusfoss.mail.core.relay.data

import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.io.IOException

/**
 * Copies bytes both ways between a local client and an open relay tunnel until either side closes,
 * fails, or sends more than [maxBytes]; then stops the other direction too. The client's first byte
 * must start a TLS handshake record, as the relay also demands, so no plain-text request ever enters
 * a tunnel.
 */
internal suspend fun pipe(
    client: ByteReader,
    clientOutput: ByteWriteChannel,
    tunnel: TunnelAttempt.Opened,
    maxBytes: Long,
) {
    coroutineScope {
        val upstream =
            launch {
                copy(client, maxBytes, firstByte = TLS_HANDSHAKE_RECORD) { bytes, count ->
                    tunnel.connection.write(bytes, offset = 0, length = count)
                }
            }
        val downstream =
            launch {
                copy(tunnel.reader, maxBytes, firstByte = null) { bytes, count ->
                    clientOutput.writeFully(bytes, startIndex = 0, endIndex = count)
                    clientOutput.flush()
                }
            }
        select {
            upstream.onJoin {}
            downstream.onJoin {}
        }
        coroutineContext.cancelChildren()
    }
}

private suspend fun copy(
    from: ByteReader,
    maxBytes: Long,
    firstByte: Byte?,
    write: suspend (ByteArray, Int) -> Unit,
) {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    try {
        var count = from.read(buffer)
        if (firstByte != null && count > 0 && buffer[0] != firstByte) return
        var total = 0L
        while (count >= 0 && total + count <= maxBytes) {
            write(buffer, count)
            total += count
            count = from.read(buffer)
        }
    } catch (expected: IOException) {
        // Either side closed or broke the connection, which ends the tunnel.
    }
}

private const val COPY_BUFFER_BYTES = 16 * 1024
private const val TLS_HANDSHAKE_RECORD: Byte = 0x16
