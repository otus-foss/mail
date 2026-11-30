package com.otusfoss.mail.core.relay.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import platform.Foundation.NSHTTPCookieAcceptPolicy
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration

/**
 * [BridgeClients] on URLSession. Each client has its own ephemeral session whose proxy settings send
 * HTTP and HTTPS through the bridge, with no cookie storage, credential storage, or URL cache.
 * Ktor's session delegate refuses URLSession's own redirects, and Ktor follows none either.
 *
 * URLSession offers no way to send `Proxy-Authorization` with a CONNECT before iOS 17, so these
 * clients send none and the bridge cannot ask for its secret. What keeps other local processes out is
 * weaker: the bridge's random port, its allow-list of the session's image hosts, and its life of one
 * session. A process that finds the port in time can open tunnels to those hosts only.
 */
class DarwinBridgeClients : BridgeClients {
    override val sendsProxyAuthorization: Boolean = false

    override fun client(bridge: BridgeAddress): HttpClient =
        HttpClient(Darwin) {
            followRedirects = false
            expectSuccess = false
            engine {
                val delegate = KtorNSURLSessionDelegate()
                val session =
                    NSURLSession.sessionWithConfiguration(
                        bridgeConfiguration(bridge.port),
                        delegate,
                        delegateQueue = null,
                    )
                usePreconfiguredSession(session, delegate)
            }
        }
}

private fun bridgeConfiguration(port: Int): NSURLSessionConfiguration =
    NSURLSessionConfiguration.ephemeralSessionConfiguration().apply {
        // CFNetwork's proxy keys; the HTTPS ones carry https:// requests as CONNECT to the bridge.
        connectionProxyDictionary =
            mapOf<Any?, Any?>(
                "HTTPEnable" to 1,
                "HTTPProxy" to BridgeAddress.HOST,
                "HTTPPort" to port,
                "HTTPSEnable" to 1,
                "HTTPSProxy" to BridgeAddress.HOST,
                "HTTPSPort" to port,
            )
        HTTPShouldSetCookies = false
        HTTPCookieAcceptPolicy = NSHTTPCookieAcceptPolicy.NSHTTPCookieAcceptPolicyNever
        HTTPCookieStorage = null
        URLCredentialStorage = null
        URLCache = null
        requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
        timeoutIntervalForRequest = REQUEST_TIMEOUT_SECONDS
        timeoutIntervalForResource = RESOURCE_TIMEOUT_SECONDS
        HTTPMaximumConnectionsPerHost = MAX_CONNECTIONS_PER_HOST
    }

private const val REQUEST_TIMEOUT_SECONDS = 30.0
private const val RESOURCE_TIMEOUT_SECONDS = 60.0
private const val MAX_CONNECTIONS_PER_HOST = 4L
