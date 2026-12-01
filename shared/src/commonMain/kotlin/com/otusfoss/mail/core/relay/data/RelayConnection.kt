package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayEndpoint

/**
 * One TLS connection to a relay, opened by a [RelayConnector]. Reads and writes are cancellable: a
 * cancelled call closes the connection, so a timeout around any call also ends the connection.
 * Calls fail with [kotlinx.io.IOException] once the connection broke or closed.
 */
interface RelayConnection {
    /** Reads up to [buffer]'s size into it and returns the count, or -1 when the relay closed. */
    suspend fun read(buffer: ByteArray): Int

    /** Writes [length] bytes of [bytes] from [offset] and flushes them. */
    suspend fun write(
        bytes: ByteArray,
        offset: Int = 0,
        length: Int = bytes.size - offset,
    )

    /** Closes the connection. Safe to call more than once and from any thread. */
    fun close()
}

/**
 * Opens [RelayConnection]s. Every call is a new TCP connection and a full TLS handshake that shares
 * nothing with earlier ones: TLS 1.3 (1.2 only with AEAD suites), SNI, ALPN `http/1.1` where the
 * platform offers it, the relay's certificate and host name checked against the trusted roots, and
 * session resumption off, so the relay cannot link two connections by a resumed session.
 */
fun interface RelayConnector {
    /** Connects to [endpoint]. Throws [RelayUnreachable] when that fails or times out. */
    suspend fun connect(endpoint: RelayEndpoint): RelayConnection
}
