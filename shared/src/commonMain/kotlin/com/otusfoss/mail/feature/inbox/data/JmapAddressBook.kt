package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.messages.data.KeptLoads
import com.otusfoss.mail.core.messages.data.contactCards
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.matching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Suggests the account's contact cards (RFC 9610, section 3), then the people of its newest mail
 * (RFC 8621, section 4.4), most frequent first. Server search matches whole words only, so it
 * loads both lists and matches the typed text on the device. Lists older than [maxAge] still
 * answer while the next ones load.
 */
class JmapAddressBook(
    private val connections: JmapConnections,
    private val limit: Int = DEFAULT_LIMIT,
    maxAge: Duration = 5.minutes,
) : AddressBook {
    private val people = KeptLoads(maxAge, load = ::load)

    override suspend fun suggestions(
        accountId: String,
        query: String,
    ): List<MailSender> =
        people
            .of(accountId)
            .orEmpty()
            .let { withContext(Dispatchers.Default) { it.matching(query) } } // Thousands of cards, off the main thread.
            .take(limit)

    override suspend fun prepare(accountId: String) {
        people.of(accountId)
    }

    private suspend fun load(accountId: String): List<MailSender>? =
        connections.withMailAccount(accountId) { account ->
            coroutineScope {
                val correspondents = async { correspondents(account) }
                (account.contactCards(CONTACT_SCAN) + correspondents.await())
                    .distinctBy { EmailAddressKey(it.address) }
                    .map { it.copy(accountKey = accountId) }
            }
        }

    private suspend fun correspondents(account: MailAccount): List<MailSender> {
        val emails =
            account.connection.request {
                val query = call(QueryMethod(EmailType, account.id, sort = NEWEST_FIRST, limit = MAIL_SCAN))
                getFound(query, EmailType, EMAIL_PROPERTIES)
            }
        return jmapDecoding {
            emails.list
                .flatMap { it.from.orEmpty() + it.to.orEmpty() + it.cc.orEmpty() }
                .filter { it.email.isNotBlank() }
                .groupBy { EmailAddressKey(it.email) }
                .values
                .sortedByDescending { it.size }
                .map { seen ->
                    MailSender(seen.firstNotNullOfOrNull { it.name?.ifBlank { null } }.orEmpty(), seen.first().email)
                }
        }
    }

    private companion object {
        const val DEFAULT_LIMIT = 20
        const val CONTACT_SCAN = 10_000
        const val MAIL_SCAN = 200
        val EMAIL_PROPERTIES = listOf("id", "receivedAt", "from", "to", "cc")
    }
}
