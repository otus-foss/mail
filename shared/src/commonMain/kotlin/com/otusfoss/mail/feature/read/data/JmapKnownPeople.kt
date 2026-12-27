package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mail.inMailbox
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.KeptLoads
import com.otusfoss.mail.core.messages.data.contactCardsOrNull
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.feature.read.domain.KnownPeople
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * The people the user knows on an account: the addresses on its contact cards (RFC 9610) and the
 * recipients of its newest [SENT_SCAN] sent emails (RFC 8621, section 4.4). Remote images load for
 * them, so a failed load, including a failed contacts request on a server that offers contacts,
 * gives none, is not kept, and the next call tries again. Every opened message asks, so each
 * account's set is kept, and one older than [maxAge] answers while the next loads.
 */
class JmapKnownPeople(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    maxAge: Duration = 10.minutes,
) : KnownPeople {
    private val known = KeptLoads(maxAge, load = ::load)

    override suspend fun addresses(accountId: String): Set<EmailAddressKey> = loaded(accountId).orEmpty()

    /**
     * The people the user knows on [accountId], or null when they could not be read, for work that
     * must tell "nobody" from "not known yet", such as the relay route's choice at sync time.
     */
    suspend fun loaded(accountId: String): Set<EmailAddressKey>? = known.of(accountId)

    private suspend fun load(accountId: String): Set<EmailAddressKey>? =
        connections.withMailAccount(accountId) { account ->
            coroutineScope {
                val sentTo = async { account.sentTo() }
                val cards = account.contactCardsOrNull(CONTACT_SCAN)
                val written = sentTo.await()
                cards
                    ?.let { found -> found.map { it.address } + written }
                    ?.map { EmailAddressKey(it) }
                    ?.filter { it.value.isNotEmpty() }
                    ?.toSet()
            }
        }

    /**
     * Everyone in To, Cc, and Bcc of the newest mail in the Sent folder; none without one. The
     * mail Mail wrote to leave a list is not the user writing to anyone ([Keywords.UNSUBSCRIBE]).
     * The emails are read at the same time, in batches the server's `maxObjectsInGet` allows.
     */
    private suspend fun MailAccount.sentTo(): List<String> {
        val sent = mailboxes.of(this).firstOrNull { it.role == MailboxRole.Sent }?.id ?: return emptyList()
        val ids = connection.call(QueryMethod(EmailType, id, inMailbox(sent), NEWEST_FIRST, SENT_SCAN)).ids
        return coroutineScope {
            ids
                .chunked(session.getBatch)
                .map { async { connection.call(GetMethod(EmailType, id, JmapIds.Of(it), PROPERTIES)).list } }
                .awaitAll()
                .flatten()
                .filterNot { it.keywords[Keywords.UNSUBSCRIBE] == true }
                .flatMap { it.to.orEmpty() + it.cc.orEmpty() + it.bcc.orEmpty() }
                .map { it.email }
        }
    }

    private companion object {
        const val CONTACT_SCAN = 500
        const val SENT_SCAN = 500
        val PROPERTIES = listOf("id", "receivedAt", "keywords", "to", "cc", "bcc")
    }
}
