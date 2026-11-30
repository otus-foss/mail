package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayCredentials
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import io.ktor.client.HttpClient
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.port
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.io.encoding.Base64

/**
 * [RelayTransport] through a loopback CONNECT bridge. Each session binds its own listener on
 * 127.0.0.1 at a random port, with a random 32-byte secret, and hands out a client from [clients]
 * that uses the listener as its HTTP proxy. Each CONNECT the bridge accepts becomes a new connection
 * from [connector] to the relay, carrying a credential from [credentials]. When the session's block
 * ends, normally or not, the client with its pooled connections, the listener, and every tunnel
 * close, so nothing of one login's session is used for another: the login ID itself is not needed.
 */
class RelayTunnels(
    private val credentials: RelayCredentials,
    private val connector: RelayConnector,
    private val clients: BridgeClients,
    private val limits: BridgeLimits = BridgeLimits(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RelayTransport {
    override suspend fun <T> session(
        endpoint: RelayEndpoint,
        loginId: String,
        block: suspend (RelaySession) -> T,
    ): T =
        SelectorManager(dispatcher).use { selector ->
            aSocket(selector).tcp().bind(BridgeAddress.HOST, port = 0).use { server ->
                val authorization = newProxyAuthorization()
                val state = SessionState()
                val bridge =
                    LoopbackBridge(
                        endpoint = endpoint,
                        opener = TunnelOpener(connector, credentials, limits.relayAnswerTimeoutMillis),
                        limits = limits,
                        authorization = authorization.takeIf { clients.sendsProxyAuthorization },
                        allowed = state::isAllowed,
                        report = state::report,
                    )
                coroutineScope {
                    val serving = launch(dispatcher) { bridge.serve(server) }
                    try {
                        clients.client(BridgeAddress(server.localAddress.port(), authorization)).use { client ->
                            block(BridgeSession(client, state))
                        }
                    } finally {
                        serving.cancel()
                    }
                }
            }
        }

    /** `Basic` credentials of the user `otus` and a new random secret, for one session's bridge. */
    private fun newProxyAuthorization(): String {
        val secret = secureRandomBytes(SECRET_BYTES).toHexString()
        return "Basic " + Base64.encode("$USER:$secret".encodeToByteArray())
    }

    private companion object {
        const val USER = "otus"
        const val SECRET_BYTES = 32
    }
}

/** The hosts a session allows and why its latest tunnel failed, shared by its bridge's coroutines. */
private class SessionState {
    private val hosts = MutableStateFlow(emptySet<String>())
    private val failure = MutableStateFlow<TunnelFailure?>(null)

    val lastFailure: TunnelFailure? get() = failure.value

    fun allow(host: String) = hosts.update { it + host.removePrefix("[").removeSuffix("]").lowercase() }

    fun isAllowed(host: String): Boolean = host in hosts.value

    /** Records a tunnel's outcome: its failure, or null once a tunnel opened. */
    fun report(outcome: TunnelFailure?) {
        failure.value = outcome
    }
}

private class BridgeSession(
    override val client: HttpClient,
    private val state: SessionState,
) : RelaySession {
    override fun allow(host: String) = state.allow(host)

    override val lastFailure: TunnelFailure? get() = state.lastFailure
}
