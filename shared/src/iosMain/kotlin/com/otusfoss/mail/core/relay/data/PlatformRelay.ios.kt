package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayCredentials
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.refTo
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

actual fun platformRelayTransport(credentials: RelayCredentials): RelayTransport =
    RelayTunnels(credentials, NetworkRelayConnector(), DarwinBridgeClients())

actual fun platformRelayHttp(): RelayHttp = ConnectionRelayHttp(NetworkRelayConnector())

@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandomBytes(count: Int): ByteArray {
    val bytes = ByteArray(count)
    if (count == 0) return bytes
    check(SecRandomCopyBytes(kSecRandomDefault, count.toULong(), bytes.refTo(0)) == errSecSuccess) {
        "The system's random generator failed"
    }
    return bytes
}
