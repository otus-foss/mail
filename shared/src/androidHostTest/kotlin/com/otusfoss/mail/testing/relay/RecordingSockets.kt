package com.otusfoss.mail.testing.relay

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.SocketFactory

/** A socket factory that records where each socket it made connected, so a test sees every outbound connection. */
class RecordingSockets : SocketFactory() {
    val connects = CopyOnWriteArrayList<InetSocketAddress>()

    /** The ports connected to, in order. */
    val ports: List<Int> get() = connects.map { it.port }

    override fun createSocket(): Socket =
        object : Socket() {
            override fun connect(
                endpoint: SocketAddress,
                timeout: Int,
            ) {
                connects += endpoint as InetSocketAddress
                super.connect(endpoint, timeout)
            }
        }

    override fun createSocket(
        host: String,
        port: Int,
    ): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(
        host: String,
        port: Int,
        localHost: InetAddress,
        localPort: Int,
    ): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(
        host: InetAddress,
        port: Int,
    ): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = connected(InetSocketAddress(address, port))

    private fun connected(address: InetSocketAddress): Socket = createSocket().apply { connect(address) }
}
