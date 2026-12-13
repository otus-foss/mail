package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mail.inMailbox
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.contactCardsOrNull
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.feature.read.domain.KnownPeople
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The people the user knows on an account: the addresses on its contact cards (RFC 9610) and the
 * recipients of its newest [SENT_SCAN] sent emails (RFC 8621, section 4.4). Remote images load for
 * them, so a failed load, including a failed contacts request on a server that offers contacts,
 * gives none, is not kept, and the next call tries again. Each account's set is kept for
 * [maxAge], since every opened message asks. The lock guards only the kept sets, so a slow server
 * holds up no other account.
 */
class JmapKnownPeople(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val maxAge: Duration = 10.minutes,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : KnownPeople {
    private val lock = Mutex()
    private var known: Map<String, Known> = emptyMap()

    override suspend fun addresses(accountId: String): Set<EmailAddressKey> = loaded(accountId).orEmpty()

    /**
     * The people the user knows on [accountId], or null when they could not be read, for work that
     * must tell "nobody" from "not known yet", such as the relay route's choice at sync time.
     */
    suspend fun loaded(accountId: String): Set<EmailAddressKey>? {
        val cached = lock.withLock { known[accountId] }?.takeIf { it.loadedAt.elapsedNow() < maxAge }
        if (cached != null) return cached.addresses
        val loaded = load(accountId)
        if (loaded != null) lock.withLock { known += accountId to Known(loaded, timeSource.markNow()) }
        return loaded
    }

    private suspend fun load(accountId: String): Set<EmailAddressKey>? =
        connections.withMailAccount(accountId) { account ->
            val cards = account.contactCardsOrNull(CONTACT_SCAN) ?: return@withMailAccount null
            (cards.map { it.address } + account.sentTo())
                .map { EmailAddressKey(it) }
                .filter { it.value.isNotEmpty() }
                .toSet()
        }

    /**
     * Everyone in To, Cc, and Bcc of the newest mail in the Sent folder; none without one. The
     * emails are read in batches the server's `maxObjectsInGet` allows.
     */
    private suspend fun MailAccount.sentTo(): List<String> {
        val sent = mailboxes.of(this).firstOrNull { it.role == MailboxRole.Sent }?.id ?: return emptyList()
        return connection
            .call(QueryMethod(EmailType, id, inMailbox(sent), NEWEST_FIRST, SENT_SCAN))
            .ids
            .chunked(session.getBatch)
            .flatMap { batch -> connection.call(GetMethod(EmailType, id, JmapIds.Of(batch), PROPERTIES)).list }
            .flatMap { it.to.orEmpty() + it.cc.orEmpty() + it.bcc.orEmpty() }
            .map { it.email }
    }

    private class Known(
        val addresses: Set<EmailAddressKey>,
        val loadedAt: TimeMark,
    )

    private companion object {
        const val CONTACT_SCAN = 500
        const val SENT_SCAN = 500
        val PROPERTIES = listOf("id", "receivedAt", "to", "cc", "bcc")
    }
}
