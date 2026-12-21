package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore

/**
 * A [RelayTokenStore] that forgets its token with the process, for tests, previews, and a platform
 * without a protected store. [refuses] makes writes and clears fail like a store whose platform
 * key is unavailable.
 */
class InMemoryRelayTokenStore(
    private var token: RelayToken? = null,
    var refuses: Boolean = false,
) : RelayTokenStore {
    override fun read(origin: String): RelayToken? = token?.takeIf { it.origin == origin }

    override fun write(token: RelayToken): Boolean {
        if (!refuses) this.token = token
        return !refuses
    }

    override fun clear(): Boolean {
        if (!refuses) token = null
        return !refuses
    }
}
