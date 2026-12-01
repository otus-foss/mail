package com.otusfoss.mail.core.relay.data

import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

/**
 * Throwaway self-signed identities made for each test run: `relay` names IP 127.0.0.1, `images`
 * names images.test, and any other name `<name>.test`.
 */
object TestTls {
    private const val BACKLOG = 50
    private val password = "otus-test".toCharArray()
    private val identities = ConcurrentHashMap<String, SelfSigned>()

    private fun identity(name: String): SelfSigned =
        identities.computeIfAbsent(name) {
            when (name) {
                "relay" -> SelfSigned("Otus test relay", ipAddress = "127.0.0.1")
                else -> SelfSigned("Otus test $name", dnsName = "$name.test")
            }
        }

    private fun keyStore(name: String): KeyStore =
        KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry(name, identity(name).keys.private, password, arrayOf(identity(name).certificate))
        }

    /** A trust manager that trusts exactly the certificates of [names]. */
    fun trust(vararg names: String): X509ExtendedTrustManager {
        val anchors =
            KeyStore.getInstance("PKCS12").apply {
                load(null, null)
                names.forEach { name -> setCertificateEntry(name, identity(name).certificate) }
            }
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(anchors)
        return factory.trustManagers.filterIsInstance<X509ExtendedTrustManager>().single()
    }

    /**
     * A server context for [name] on the default TLS provider (Conscrypt under Robolectric).
     * [fullHandshakes] counts the handshakes that sent a certificate: a resumed session sends none.
     * Conscrypt asks for the certificate before it decides to resume, so the count is exact only on
     * the JDK's provider.
     */
    fun server(
        name: String,
        fullHandshakes: AtomicInteger = AtomicInteger(),
    ): SSLContext {
        val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        factory.init(keyStore(name), password)
        val keys = factory.keyManagers.filterIsInstance<X509ExtendedKeyManager>().single()
        return SSLContext.getInstance("TLS").apply { init(arrayOf(CountingKeys(keys, fullHandshakes)), null, null) }
    }

    /** A TLS listener for [name] on 127.0.0.1 at a free port, offering ALPN `http/1.1`. */
    fun serverSocket(
        name: String,
        fullHandshakes: AtomicInteger = AtomicInteger(),
    ): SSLServerSocket {
        val factory = server(name, fullHandshakes).serverSocketFactory
        val socket = factory.createServerSocket(0, BACKLOG, FakeRelay.LOOPBACK) as SSLServerSocket
        socket.sslParameters = socket.sslParameters.apply { applicationProtocols = arrayOf("http/1.1") }
        return socket
    }

    private class CountingKeys(
        private val keys: X509ExtendedKeyManager,
        private val count: AtomicInteger,
    ) : X509ExtendedKeyManager() {
        override fun chooseServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            socket: Socket?,
        ): String? = counted(keys.chooseServerAlias(keyType, issuers, socket))

        override fun chooseEngineServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            engine: SSLEngine?,
        ): String? = counted(keys.chooseEngineServerAlias(keyType, issuers, engine))

        /** Counts a handshake when [alias] means a certificate goes out. */
        private fun counted(alias: String?): String? {
            if (alias != null) count.incrementAndGet()
            return alias
        }

        override fun getServerAliases(
            keyType: String?,
            issuers: Array<out Principal>?,
        ): Array<String>? = keys.getServerAliases(keyType, issuers)

        override fun getClientAliases(
            keyType: String?,
            issuers: Array<out Principal>?,
        ): Array<String>? = keys.getClientAliases(keyType, issuers)

        override fun chooseClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            socket: Socket?,
        ): String? = null

        override fun getCertificateChain(alias: String?): Array<X509Certificate>? = keys.getCertificateChain(alias)

        override fun getPrivateKey(alias: String?): PrivateKey? = keys.getPrivateKey(alias)
    }
}
