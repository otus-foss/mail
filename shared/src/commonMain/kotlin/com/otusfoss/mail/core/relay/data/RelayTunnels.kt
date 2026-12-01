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
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlin.io.encoding.Base64

/**
 * [RelayTransport] through a loopback CONNECT bridge. Each session binds its own listener on
 * 127.0.0.1 at a random port, with a random 32-byte secret, and hands out a client from [clients]
 * that uses the listener as its HTTP proxy. Each CONNECT the bridge accepts becomes a new connection
 * from [connector] to the relay, carrying a credential from [credentials]. When the session's block
 * ends, normally or not, the client with its pooled connections, the listener, and every tunnel
 * close, so nothing of one login's session is used for another: the login ID itself is not needed.
 *
 * A session's `lastFailure` records relay refusals and, for clients that send the secret, the
 * bridge's own: [TunnelFailure.Forbidden] for a host not allowed and [TunnelFailure.Busy] when no
 * tunnel came free in time. Without the secret, a refusal could come from another local process,
 * so only relay outcomes and the session's own tunnel cap are recorded.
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
                val secured = clients.sendsProxyAuthorization
                val state = SessionState(tunnelCap = if (secured) null else limits.minSessionTunnels)
                val opener =
                    TunnelOpener(connector, credentials, limits.relayAnswerTimeoutMillis, limits.openTimeoutMillis)
                val bridge = LoopbackBridge(endpoint, opener, limits, authorization.takeIf { secured }, gate = state)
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

/**
 * The hosts a session allows and why its latest tunnel failed, shared by its bridge's coroutines.
 * With a [tunnelCap], the session admits at most that many tunnels, or three per allowed host when
 * that is more; past it, CONNECTs are refused and the session reports [TunnelFailure.Busy].
 */
private class SessionState(
    private val tunnelCap: Int?,
) : TunnelGate {
    private val hosts = MutableStateFlow(emptySet<String>())
    private val failure = MutableStateFlow<TunnelFailure?>(null)
    private val admitted = MutableStateFlow(0)

    val lastFailure: TunnelFailure? get() = failure.value

    fun allow(host: String) = hosts.update { it + host.removePrefix("[").removeSuffix("]").lowercase() }

    override fun admits(host: String): Boolean {
        val allowed = host in hosts.value
        val cap = tunnelCap?.let { maxOf(it, TUNNELS_PER_HOST * hosts.value.size) }
        val withinCap = !allowed || cap == null || admitted.updateAndGet { it + 1 } <= cap
        if (!withinCap) failure.value = TunnelFailure.Busy
        return allowed && withinCap
    }

    /** Records a tunnel's outcome: its failure, or null once a tunnel opened. */
    override fun report(outcome: TunnelFailure?) {
        failure.value = outcome
    }

    private companion object {
        const val TUNNELS_PER_HOST = 3
    }
}

private class BridgeSession(
    override val client: HttpClient,
    private val state: SessionState,
) : RelaySession {
    override fun allow(host: String) = state.allow(host)

    override val lastFailure: TunnelFailure? get() = state.lastFailure
}
