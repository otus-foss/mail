package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayCredentials

/**
 * This platform's [RelayTransport]: [RelayTunnels] with the platform's TLS connector to the relay and
 * its HTTP engine behind the loopback bridge.
 */
expect fun platformRelayTransport(credentials: RelayCredentials): RelayTransport

/** This platform's [RelayHttp]: [ConnectionRelayHttp] over the platform's TLS connector. */
expect fun platformRelayHttp(): RelayHttp

/** [count] bytes from the platform's cryptographically secure random generator. */
internal expect fun secureRandomBytes(count: Int): ByteArray
