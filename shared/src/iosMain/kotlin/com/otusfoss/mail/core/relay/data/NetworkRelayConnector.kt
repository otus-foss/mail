package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import platform.Network._nw_content_context_default_message
import platform.Network.nw_connection_cancel
import platform.Network.nw_connection_create
import platform.Network.nw_connection_receive
import platform.Network.nw_connection_send
import platform.Network.nw_connection_set_queue
import platform.Network.nw_connection_set_state_changed_handler
import platform.Network.nw_connection_start
import platform.Network.nw_connection_state_cancelled
import platform.Network.nw_connection_state_failed
import platform.Network.nw_connection_state_ready
import platform.Network.nw_connection_state_waiting
import platform.Network.nw_connection_t
import platform.Network.nw_endpoint_create_host
import platform.Network.nw_error_get_error_code
import platform.Network.nw_parameters_create_secure_tcp
import platform.Network.nw_tcp_options_set_connection_timeout
import platform.Network.nw_tls_copy_sec_protocol_options
import platform.Security.sec_protocol_options_add_tls_application_protocol
import platform.Security.sec_protocol_options_append_tls_ciphersuite
import platform.Security.sec_protocol_options_set_min_tls_protocol_version
import platform.Security.sec_protocol_options_set_tls_resumption_enabled
import platform.Security.sec_protocol_options_set_tls_tickets_enabled
import platform.Security.tls_ciphersuite_AES_128_GCM_SHA256
import platform.Security.tls_ciphersuite_AES_256_GCM_SHA384
import platform.Security.tls_ciphersuite_CHACHA20_POLY1305_SHA256
import platform.Security.tls_ciphersuite_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256
import platform.Security.tls_ciphersuite_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384
import platform.Security.tls_ciphersuite_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256
import platform.Security.tls_ciphersuite_ECDHE_RSA_WITH_AES_128_GCM_SHA256
import platform.Security.tls_ciphersuite_ECDHE_RSA_WITH_AES_256_GCM_SHA384
import platform.Security.tls_ciphersuite_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256
import platform.Security.tls_protocol_version_TLSv12
import platform.darwin.NSObject
import platform.darwin.dispatch_data_apply
import platform.darwin.dispatch_data_create
import platform.darwin.dispatch_queue_create
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * [RelayConnector] on Network.framework. Each connection is a new `nw_connection` with TLS 1.2 at
 * least and AEAD suites only, ALPN `http/1.1`, and both session resumption and session tickets off.
 * Network.framework sends SNI and checks the relay's certificate and host name against the system's
 * roots, from the host endpoint.
 */
@OptIn(ExperimentalForeignApi::class)
class NetworkRelayConnector(
    private val connectTimeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
    private val handshakeTimeoutMillis: Long = DEFAULT_TIMEOUT_SECONDS * MILLIS_PER_SECOND,
) : RelayConnector {
    override suspend fun connect(endpoint: RelayEndpoint): RelayConnection {
        val parameters =
            nw_parameters_create_secure_tcp(
                { tls -> configureTls(nw_tls_copy_sec_protocol_options(tls)) },
                { tcp -> nw_tcp_options_set_connection_timeout(tcp, connectTimeoutSeconds.convert()) },
            )
        val connection =
            nw_connection_create(nw_endpoint_create_host(endpoint.host, endpoint.port.toString()), parameters)
        nw_connection_set_queue(connection, dispatch_queue_create("com.otusfoss.mail.relay", null))
        try {
            withTimeout(handshakeTimeoutMillis) { awaitReady(connection) }
        } catch (error: TimeoutCancellationException) {
            nw_connection_cancel(connection)
            throw RelayUnreachable("TLS to the relay timed out", error)
        }
        return NetworkRelayConnection(connection)
    }

    private fun configureTls(options: NSObject?) {
        sec_protocol_options_set_min_tls_protocol_version(options, tls_protocol_version_TLSv12)
        sec_protocol_options_set_tls_resumption_enabled(options, false)
        sec_protocol_options_set_tls_tickets_enabled(options, false)
        sec_protocol_options_add_tls_application_protocol(options, "http/1.1")
        AEAD_SUITES.forEach { sec_protocol_options_append_tls_ciphersuite(options, it) }
    }

    private suspend fun awaitReady(connection: nw_connection_t) =
        suspendCancellableCoroutine { continuation ->
            nw_connection_set_state_changed_handler(connection) { state, error ->
                if (!continuation.isActive) return@nw_connection_set_state_changed_handler
                when (state) {
                    nw_connection_state_ready -> {
                        continuation.resume(Unit)
                    }

                    nw_connection_state_failed, nw_connection_state_waiting, nw_connection_state_cancelled -> {
                        nw_connection_cancel(connection)
                        continuation.resumeWithException(unreachable(error))
                    }
                }
            }
            continuation.invokeOnCancellation { nw_connection_cancel(connection) }
            nw_connection_start(connection)
        }

    private companion object {
        const val DEFAULT_TIMEOUT_SECONDS = 10
        const val MILLIS_PER_SECOND = 1_000L
        val AEAD_SUITES =
            listOf(
                tls_ciphersuite_AES_128_GCM_SHA256,
                tls_ciphersuite_AES_256_GCM_SHA384,
                tls_ciphersuite_CHACHA20_POLY1305_SHA256,
                tls_ciphersuite_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256,
                tls_ciphersuite_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384,
                tls_ciphersuite_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256,
                tls_ciphersuite_ECDHE_RSA_WITH_AES_128_GCM_SHA256,
                tls_ciphersuite_ECDHE_RSA_WITH_AES_256_GCM_SHA384,
                tls_ciphersuite_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256,
            )
    }
}

@OptIn(ExperimentalForeignApi::class)
private class NetworkRelayConnection(
    private val connection: nw_connection_t,
) : RelayConnection {
    override suspend fun read(buffer: ByteArray): Int {
        val received = receive(buffer.size) ?: return -1
        received.copyInto(buffer)
        return received.size
    }

    /** Up to [maxBytes] bytes, or null once the relay closed its side. */
    private suspend fun receive(maxBytes: Int): ByteArray? =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { close() }
            nw_connection_receive(connection, 1u, maxBytes.convert()) { content, _, isComplete, error ->
                val bytes = content?.let(::bytesOf) ?: ByteArray(0)
                when {
                    bytes.isNotEmpty() -> {
                        continuation.resume(bytes)
                    }

                    error != null -> {
                        continuation.resumeWithException(
                            IOException("Relay connection failed (${errorCode(error)})"),
                        )
                    }

                    isComplete -> {
                        continuation.resume(null)
                    }

                    else -> {
                        continuation.resumeWithException(IOException("The relay sent nothing"))
                    }
                }
            }
        }

    override suspend fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) {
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
}

/** The bytes of a `dispatch_data_t`, which may be made of several regions. */
@OptIn(ExperimentalForeignApi::class)
private fun bytesOf(data: NSObject): ByteArray {
    var bytes = ByteArray(0)
    dispatch_data_apply(data) { _, _, region, size ->
        if (region != null) bytes += region.reinterpret<ByteVar>().readBytes(size.convert())
        true
    }
    return bytes
}

/** TLS to the relay failed, or no network path to it exists. */
@OptIn(ExperimentalForeignApi::class)
private fun unreachable(error: NSObject?) = RelayUnreachable("TLS to the relay failed (${errorCode(error)})")

@OptIn(ExperimentalForeignApi::class)
private fun errorCode(error: NSObject?): Int = error?.let { nw_error_get_error_code(it) } ?: 0
