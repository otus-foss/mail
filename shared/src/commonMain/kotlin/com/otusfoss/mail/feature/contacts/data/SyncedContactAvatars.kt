package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.core.avatar.ContactAvatar
import com.otusfoss.core.avatar.ContactAvatarSource
import com.otusfoss.core.avatar.avatarEmailKey
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapLoginAccount
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.MailCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

/**
 * Answers for senders who are on no contact card without searching the server for each of them. One
 * request brings the addresses on the synced cards up to date and shows whether every card is there;
 * see [CardAddresses]. All other senders, and all of them while that is not certain, go to [server].
 */
internal class SyncedContactAvatars(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val server: ContactAvatarSource,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val decoding: CoroutineContext = Dispatchers.Default,
) : ContactAvatarSource {
    private val lock = Mutex()
    private val logins = mutableMapOf<String, CardAddresses>()

    // Counts the changes to contacts this device knows of, so a check from before one no longer counts.
    @Volatile
    private var changes = 0

    override suspend fun avatar(
        request: AvatarRequest,
        allowExternalImages: Boolean,
    ): ContactAvatar? = if (isOnNoCard(request)) null else server.avatar(request, allowExternalImages)

    /** Makes the next lookup ask the server for changes, as after the user changed a contact. */
    fun contactsChanged() {
        changes++
    }

    private suspend fun isOnNoCard(request: AvatarRequest): Boolean {
        val contacts = contactsOf(request.accountKey) ?: return false
        return addressesOf(contacts).lack(avatarEmailKey(request.email), contacts, changes)
    }

    /** The account [server] searches; null when there is none or it cannot be reached, which [server] then reports. */
    private suspend fun contactsOf(loginId: String): JmapLoginAccount? =
        try {
            connections.account(loginId, JmapCapability.CONTACTS)
        } catch (_: JmapException) {
            null
        } catch (_: LoginStoreException) {
            null
        }

    /** A login that connects again gets a new connection, so what was known before no longer counts. */
    private suspend fun addressesOf(contacts: JmapLoginAccount): CardAddresses =
        lock.withLock {
            logins[contacts.login.id]?.takeIf { it.isOf(contacts) }
                ?: CardAddresses(contacts.connection, contacts.id, cache, nowMillis, decoding)
                    .also { logins[contacts.login.id] = it }
        }
}
