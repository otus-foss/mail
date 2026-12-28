package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.contacts.ContactCardFilter
import com.otusfoss.core.jmap.contacts.ContactCardType
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.jscontact.Card
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import kotlinx.serialization.json.JsonPrimitive

/**
 * [ContactRepository.findCreated]'s answer for as many of [cards], from the first, as one request
 * can name. Of several cards with the same uid, each gets a card of its own.
 */
internal suspend fun JmapConnection.createdCards(
    book: BookKey,
    cards: List<Card>,
    ignore: Set<CardKey>,
): List<CardKey?>? {
    val session = session()
    val names = session.fitting(cards.asSequence().map { JsonPrimitive(it.uid.orEmpty()) }, session.getBatch)
    val asked = cards.take(names.size)
    val uids = asked.mapNotNull { it.uid }.distinct()
    val found = if (uids.isEmpty()) emptyList() else cardsWithUids(book, uids) ?: return null
    val free =
        found
            .groupBy({ it.first }, { CardKey(book.loginId, book.accountId, it.second) })
            .mapValues { (_, keys) -> ArrayDeque(keys.filter { it !in ignore }) }
    return asked.map { free[it.uid]?.removeFirstOrNull() }
}

/**
 * The uid and id of each card in [book] with one of [uids] (RFC 9610, section 3.3); null when the
 * answer to several may leave cards out, because the server cut it short or did not name their uids.
 */
private suspend fun JmapConnection.cardsWithUids(
    book: BookKey,
    uids: List<String>,
): List<Pair<String, String>>? {
    val filter = anyOf(uids.map { ContactCardFilter(inAddressBook = book.bookId, uid = it).toFilter() })
    lateinit var query: JmapCall<QueryResult>
    lateinit var cards: JmapCall<GetResult<Card>>
    val response =
        send {
            query = call(QueryMethod(ContactCardType, book.accountId, filter))
            cards = getFound(query, ContactCardType, listOf("id", "uid"))
        }
    // The query's own error says why; the lookup that depends on it would only fail its reference.
    val matches = response[query]
    val found =
        response[cards].list.mapNotNull { card -> card.id?.let { id -> (card.uid ?: uids.singleOrNull()) to id } }
    val cutShort = matches.limit?.let { matches.ids.size >= it } == true
    if (uids.size > 1 && (cutShort || found.any { (uid, _) -> uid == null })) return null
    return found.mapNotNull { (uid, id) -> uid?.let { it to id } }
}
