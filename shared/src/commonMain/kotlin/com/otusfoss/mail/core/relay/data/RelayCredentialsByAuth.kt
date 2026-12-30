package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayCredentials
import com.otusfoss.mail.core.relay.domain.RelayEndpoint

/**
 * The credential each relay's [RelayAuth] asks for: a token from [privacyPass], the static secret as
 * `Bearer`, or none.
 */
class RelayCredentialsByAuth(
    private val privacyPass: RelayCredentials,
) : RelayCredentials {
    override suspend fun prepare(endpoint: RelayEndpoint) {
        if (endpoint.auth == RelayAuth.PrivacyPass) privacyPass.prepare(endpoint)
    }

    override suspend fun next(endpoint: RelayEndpoint): String? =
        when (val auth = endpoint.auth) {
            RelayAuth.PrivacyPass -> privacyPass.next(endpoint)
            is RelayAuth.Static -> "Bearer ${auth.token}"
            RelayAuth.None -> null
        }

    override suspend fun rejected(
        endpoint: RelayEndpoint,
        value: String,
    ) {
        if (endpoint.auth == RelayAuth.PrivacyPass) privacyPass.rejected(endpoint, value)
    }
}
