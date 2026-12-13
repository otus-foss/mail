package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayEndpoint

/** One plain HTTP/1.1 request to a relay itself, such as a token batch or its health check. */
class RelayRequest(
    val method: String,
    val path: String,
    val headers: List<Pair<String, String>> = emptyList(),
    val body: ByteArray = ByteArray(0),
)

/** A relay's answer to a [RelayRequest]. Header names compare without case. */
class RelayResponse(
    val status: Int,
    val headers: List<Pair<String, String>>,
    val body: ByteArray,
) {
    fun header(name: String): String? = headers.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

    fun headers(name: String): List<String> =
        headers.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }
}

/**
 * Sends requests to a relay. Each call opens a new TLS connection with session resumption off, so
 * no request can be linked to another, or to a tunnel, by a resumed session; the connection closes
 * after the answer. Throws [RelayUnreachable] when the relay cannot be reached or answers with more
 * than [maxResponseBytes] or something that is not HTTP/1.1.
 */
interface RelayHttp {
    suspend fun exchange(
        endpoint: RelayEndpoint,
        request: RelayRequest,
        maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    ): RelayResponse
}

/** The relay could not be reached, or its answer broke the protocol. */
class RelayUnreachable(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

const val DEFAULT_MAX_RESPONSE_BYTES: Int = 1 shl 20
