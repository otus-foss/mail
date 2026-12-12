package com.otusfoss.mail.core.relay.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * [BridgeClients] on OkHttp. Each client sends every request through the bridge as an HTTP proxy,
 * with the bridge's secret as preemptive `Proxy-Authorization` on each CONNECT, and resolves no host
 * name itself: its only route is the bridge's loopback address, so nothing can go direct. It has its
 * own connection pool, follows no redirect, retries nothing, and has no cookie jar and no cache.
 * TLS with the image host runs on a new [SSLContext] per client, so no image host can link two
 * sessions, or two logins, by resuming a TLS session; it is checked against [imageTrust], or the
 * system's roots when that is null. Its TCP sockets, all to the bridge, come from [sockets].
 */
class OkHttpBridgeClients(
    private val imageTrust: X509TrustManager? = null,
    private val sockets: SocketFactory = SocketFactory.getDefault(),
) : BridgeClients {
    override val sendsProxyAuthorization: Boolean = true

    override fun client(bridge: BridgeAddress): HttpClient {
        val trust = imageTrust ?: systemTrust()
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(trust), null)
        return HttpClient(OkHttp) {
            followRedirects = false
            expectSuccess = false
            engine {
                config {
                    throughBridge(bridge)
                    socketFactory(sockets)
                    sslSocketFactory(context.socketFactory, trust)
                }
            }
        }
    }
}

/** The system's trust manager, as OkHttp itself would use it. */
private fun systemTrust(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
}

private fun OkHttpClient.Builder.throughBridge(bridge: BridgeAddress) {
    val loopback = InetAddress.getByAddress(BridgeAddress.HOST, LOOPBACK_BYTES)
    proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(loopback, bridge.port)))
    // OkHttp asks first with an "OkHttp-Preemptive" challenge, before it sends the CONNECT. A real
    // 407 after that means the bridge refused the secret, and asking again cannot help.
    proxyAuthenticator { _, response ->
        val request = response.request
        if (request.header(PROXY_AUTHORIZATION) != null) return@proxyAuthenticator null
        request
            .newBuilder()
            .header(PROXY_AUTHORIZATION, bridge.proxyAuthorization)
            .build()
    }
    dns(LoopbackOnlyDns(loopback))
    connectionPool(ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_SECONDS, TimeUnit.SECONDS))
    followRedirects(false)
    followSslRedirects(false)
    retryOnConnectionFailure(false)
    cookieJar(CookieJar.NO_COOKIES)
    cache(null)
    connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    writeTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
}

/** Resolves the bridge's own address and nothing else, so no request can find a direct route. */
private class LoopbackOnlyDns(
    private val loopback: InetAddress,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        if (hostname != BridgeAddress.HOST) throw UnknownHostException("A relay session resolves no host")
        return listOf(loopback)
    }
}

/** 127.0.0.1 as bytes, so making the address never asks a resolver. */
private val LOOPBACK_BYTES =
    BridgeAddress.HOST
        .split('.')
        .map { it.toInt().toByte() }
        .toByteArray()
private const val PROXY_AUTHORIZATION = "Proxy-Authorization"
private const val MAX_IDLE_CONNECTIONS = 4
private const val KEEP_ALIVE_SECONDS = 30L
private const val CONNECT_TIMEOUT_SECONDS = 10L
private const val READ_TIMEOUT_SECONDS = 30L
private const val CALL_TIMEOUT_SECONDS = 60L
