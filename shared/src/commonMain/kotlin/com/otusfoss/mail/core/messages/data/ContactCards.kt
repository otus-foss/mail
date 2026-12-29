package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.contacts.ContactCardType
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.serialization.json.JsonPrimitive

/**
 * The names and addresses on the first [limit] contact cards of the login's address books
 * (RFC 9610, section 3). Empty when the server has no contacts or cannot list them, so callers
 * still work from mail alone.
 */
internal suspend fun MailAccount.contactCards(limit: Int): List<MailSender> = contactCardsOrNull(limit).orEmpty()

/**
 * [contactCards], but null when the server offers contacts and the request failed, for callers that
 * must not take a failure for an empty address book. Empty when the server has no contacts.
 */
internal suspend fun MailAccount.contactCardsOrNull(limit: Int): List<MailSender>? {
    val books = session.accountFor(JmapCapability.CONTACTS) ?: return emptyList()
    return try {
        val page = session.getBatch
        val cards =
            buildList {
                do {
                    val next = mapOf("position" to JsonPrimitive(size))
                    val found =
                        connection.request {
                            val query = call(QueryMethod(ContactCardType, books, limit = page, extra = next))
                            getFound(query, ContactCardType, CARD_PROPERTIES)
                        }
                    addAll(found.list)
                } while (found.list.size == page && size < limit)
            }
        jmapDecoding {
            cards.flatMap { card ->
                card.emails
                    .orEmpty()
                    .values
                    .map { MailSender(card.name?.full.orEmpty(), it.address) }
            }
        }
    } catch (expected: JmapException) {
        null
    }
}

private val CARD_PROPERTIES = listOf("id", "name", "emails")
