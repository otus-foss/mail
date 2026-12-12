package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException

/**
 * [RelayHttp] over a new [RelayConnection] per request: writes one HTTP/1.1 request with `Host`,
 * `Content-Length` and `Connection: close`, reads the answer (sized by `Content-Length`, chunked, or
 * up to the close), and closes the connection. The head and body together are capped at the call's
 * `maxResponseBytes`, and the whole exchange at [timeoutMillis]. Connecting, reading, and closing all
 * run on [dispatcher], whatever thread calls, since a platform socket may block, and Android refuses
 * network work, a TLS close included, on the main thread.
 */
class ConnectionRelayHttp(
    private val connector: RelayConnector,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RelayHttp {
    override suspend fun exchange(
        endpoint: RelayEndpoint,
        request: RelayRequest,
        maxResponseBytes: Int,
    ): RelayResponse = withContext(dispatcher) { exchangeHere(endpoint, request, maxResponseBytes) }

    private suspend fun exchangeHere(
        endpoint: RelayEndpoint,
        request: RelayRequest,
        maxResponseBytes: Int,
    ): RelayResponse {
        val bytes = requestBytes(endpoint, request)
        val connection = connector.connect(endpoint)
        val response =
            try {
                withTimeoutOrNull(timeoutMillis) {
                    connection.write(bytes)
                    ByteReader(connection::read).readResponse(request.method, maxResponseBytes)
                }
            } catch (error: IOException) {
                throw RelayUnreachable("the relay's answer broke the protocol or the connection", error)
            } finally {
                connection.close()
            }
        return response ?: throw RelayUnreachable("the relay did not answer in time")
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 30_000L
    }
}

/**
 * The request's bytes. `Content-Length` is left out only for a GET or HEAD without a body. Throws
 * [IllegalArgumentException] for a relay host or a field that could split the head.
 */
internal fun requestBytes(
    endpoint: RelayEndpoint,
    request: RelayRequest,
): ByteArray {
    require(isHostName(endpoint.host) || isIpv6Literal(endpoint.host)) { "Bad relay host" }
    require(request.method.isNotEmpty() && request.method.all { it in 'A'..'Z' }) { "Bad method" }
    require(request.path.startsWith('/') && request.path.all { it.code in VISIBLE_ASCII }) { "Bad path" }
    request.headers.forEach { (name, value) ->
        require(name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '-' }) { "Bad header name" }
        require(value.all { it.code in VISIBLE_ASCII || it == ' ' }) { "Bad header value" }
        require(name.lowercase() !in FRAMING_HEADERS) { "The request sets its own framing headers" }
    }
    val name = if (':' in endpoint.host) "[${endpoint.host}]" else endpoint.host
    val host = if (endpoint.port == HTTPS_PORT) name else "$name:${endpoint.port}"
    val bodiless = request.body.isEmpty() && request.method in BODILESS_METHODS
    val head =
        buildString {
            append("${request.method} ${request.path} HTTP/1.1\r\n")
            append("Host: $host\r\n")
            request.headers.forEach { (name, value) -> append("$name: $value\r\n") }
            if (!bodiless) append("Content-Length: ${request.body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
    return head.encodeToByteArray() + request.body
}

private const val FIRST_VISIBLE = 0x21
private const val LAST_VISIBLE = 0x7e
private val VISIBLE_ASCII = FIRST_VISIBLE..LAST_VISIBLE
private val FRAMING_HEADERS = setOf("host", "content-length", "connection", "transfer-encoding")
private const val HTTPS_PORT = 443
private val BODILESS_METHODS = setOf("GET", "HEAD")
