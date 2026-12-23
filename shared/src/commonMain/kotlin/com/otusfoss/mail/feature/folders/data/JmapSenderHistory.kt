package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.mail.core.mail.EMAIL_FOLDERS_PROPERTIES
import com.otusfoss.mail.core.mail.EmailFoldersType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.NEWEST_FIRST
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.messages.data.KeptLoads
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.folders.domain.SenderHistory
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.minutes

/**
 * Reads the folders of the sender's newest [limit] messages with one `Email/query` filtered by
 * `from` and one `Email/get` of their `mailboxIds` (RFC 8621, sections 4.4 and 4.2). The server
 * matches `from` as text in the From header, so the address alone finds that sender's mail. The bar,
 * the menu, and the Move sheet of one message all ask, so a sender's folders are kept.
 */
class JmapSenderHistory(
    private val connections: JmapConnections,
    private val limit: Int = DEFAULT_LIMIT,
) : SenderHistory {
    private val folders =
        KeptLoads<Pair<String, String>, List<Set<String>>>(MAX_AGE) { (accountId, address) ->
            connections.withMailAccount(accountId) { query(it, address) }
        }

    override suspend fun recentFolders(message: MailMessage): List<Set<String>> {
        val address = message.sender.address
        if (address.isBlank() || message.emailId.isEmpty()) return emptyList()
        return folders.of(message.location.accountId to address).orEmpty()
    }

    private suspend fun query(
        account: MailAccount,
        address: String,
    ): List<Set<String>> {
        val emails =
            account.connection.request {
                val filter = filterCondition("from", JsonPrimitive(address))
                val query = call(QueryMethod(EmailFoldersType, account.id, filter, NEWEST_FIRST, limit))
                getFound(query, EmailFoldersType, EMAIL_FOLDERS_PROPERTIES)
            }
        return jmapDecoding { emails.list.map { email -> email.mailboxIds.filterValues { it }.keys } }
    }

    private companion object {
        const val DEFAULT_LIMIT = 50
        val MAX_AGE = 5.minutes
    }
}
