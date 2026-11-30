package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayCredentials
import java.security.SecureRandom

actual fun platformRelayTransport(credentials: RelayCredentials): RelayTransport =
    RelayTunnels(credentials, TlsRelayConnector(), OkHttpBridgeClients())

actual fun platformRelayHttp(): RelayHttp = ConnectionRelayHttp(TlsRelayConnector())

internal actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also(SecureRandom()::nextBytes)
