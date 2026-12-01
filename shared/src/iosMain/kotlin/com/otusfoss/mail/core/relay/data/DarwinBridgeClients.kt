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
 * HTTP and HTTPS through the bridge, with no cookie storage, credential storage, or URL cache, and
 * a fixed `Accept-Language`, so the device's languages never reach an image host. Ktor's session
 * delegate refuses URLSession's own redirects, and Ktor follows none either.
 *
 * URLSession offers no way to send `Proxy-Authorization` with a CONNECT before iOS 17, and the app
 * runs from iOS 15.3, so these clients send none and the bridge cannot ask for its secret. What
 * keeps other local processes out is weaker: the bridge's random port, its life of one session, an
 * allow-list it does not reveal (a host it refuses gets the same answer as a failed tunnel), and a
 * cap on the tunnels of a session. A process that finds the port in time can still open a few
 * tunnels to the session's image hosts, spending the user's tokens. A follow-up for iOS 17 and later:
 * `proxyConfigurations` with `nw_proxy_config_set_username_and_password`, once the SDK bindings
 * have them, so the bridge can require the secret there.
 *
 * Before shipping, check on a device with a packet capture that nothing goes direct, which no test
 * here can show: that HTTPS requests reach the bridge through the proxy dictionary at all, that
 * URLSession makes no HTTPS/SVCB DNS lookup for image hosts, that it never moves to HTTP/3 through
 * an `Alt-Svc` answer (QUIC would bypass an HTTP proxy), and that no TLS session to an image host
 * is resumed across two ephemeral sessions.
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
        HTTPAdditionalHeaders = mapOf<Any?, Any?>("Accept-Language" to FIXED_LANGUAGE)
    }

private const val FIXED_LANGUAGE = "en"
private const val REQUEST_TIMEOUT_SECONDS = 30.0
private const val RESOURCE_TIMEOUT_SECONDS = 60.0
private const val MAX_CONNECTIONS_PER_HOST = 4L
