package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore

/**
 * A [RelayTokenStore] that forgets its token with the process, for tests, previews, and a platform
 * without a protected store. [refusesWrites] makes it refuse like a store whose platform key is
 * unavailable.
 */
class InMemoryRelayTokenStore(
    private var token: RelayToken? = null,
    var refusesWrites: Boolean = false,
) : RelayTokenStore {
    override fun read(): RelayToken? = token

    override fun write(token: RelayToken): Boolean {
        if (refusesWrites) return false
        this.token = token
        return true
    }

    override fun clear() {
        token = null
    }
}
