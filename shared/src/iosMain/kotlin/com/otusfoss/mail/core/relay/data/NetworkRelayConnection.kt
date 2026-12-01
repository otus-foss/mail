package com.otusfoss.mail.core.relay.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.IOException
import platform.Network._nw_content_context_default_message
import platform.Network.nw_connection_cancel
import platform.Network.nw_connection_receive
import platform.Network.nw_connection_send
import platform.Network.nw_connection_t
import platform.darwin.NSObject
import platform.darwin.dispatch_data_apply
import platform.darwin.dispatch_data_create
import platform.darwin.dispatch_data_get_size
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * An open `nw_connection` to the relay. A cancelled read or write cancels the connection. The relay's
 * end of stream may come with its last bytes; the read after those returns -1.
 */
@OptIn(ExperimentalForeignApi::class)
internal class NetworkRelayConnection(
    private val connection: nw_connection_t,
) : RelayConnection {
    private var ended = false

    override suspend fun read(buffer: ByteArray): Int =
        when {
            buffer.isEmpty() -> 0
            ended -> -1
            else -> receiveInto(buffer)
        }

    private suspend fun receiveInto(buffer: ByteArray): Int {
        val received = receive(buffer.size)
        ended = received.complete
        received.bytes.copyInto(buffer)
        return if (received.bytes.isEmpty()) -1 else received.bytes.size
    }

    /** Up to [maxBytes] bytes, and whether the relay's side ended with them. */
    private suspend fun receive(maxBytes: Int): Received =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { close() }
            nw_connection_receive(connection, 1u, maxBytes.convert()) { content, _, isComplete, error ->
                val bytes = content?.let(::bytesOf) ?: ByteArray(0)
                if (bytes.isEmpty() && error != null) {
                    continuation.resumeWithException(IOException("Relay connection failed (${errorCode(error)})"))
                } else {
                    continuation.resume(Received(bytes, complete = isComplete || bytes.isEmpty()))
                }
            }
        }

    override suspend fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) {
        require(offset >= 0 && length >= 0 && offset <= bytes.size - length) { "Bad range" }
        if (length == 0) return
        val data = bytes.usePinned { dispatch_data_create(it.addressOf(offset), length.convert(), null, null) }
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { close() }
            nw_connection_send(connection, data, _nw_content_context_default_message, true) { error ->
                if (error == null) {
                    continuation.resume(Unit)
                } else {
                    continuation.resumeWithException(IOException("Relay connection failed (${errorCode(error)})"))
                }
            }
        }
    }

    override fun close() = nw_connection_cancel(connection)

    private class Received(
        val bytes: ByteArray,
        val complete: Boolean,
    )
}

/** The bytes of a `dispatch_data_t`, which may be made of several regions, copied once. */
@OptIn(ExperimentalForeignApi::class)
private fun bytesOf(data: NSObject): ByteArray {
    val bytes = ByteArray(dispatch_data_get_size(data).convert())
    if (bytes.isEmpty()) return bytes
    bytes.usePinned { pinned ->
        dispatch_data_apply(data) { _, offset, region, size ->
            memcpy(pinned.addressOf(offset.convert()), region, size)
            true
        }
    }
    return bytes
}
