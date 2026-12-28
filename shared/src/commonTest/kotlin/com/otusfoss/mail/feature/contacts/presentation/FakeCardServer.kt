package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.Name
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAnswer
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import com.otusfoss.mail.feature.contacts.domain.ContactWriteException
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot

/**
 * A server that keeps [cards] and logs each request it gets, such as `create Ada, Grace`.
 * [beforeRequest] can fail a request before the server did anything, and [beforeAnswer] after it
 * did everything, which loses the answer.
 */
internal class FakeCardServer(
    private val limit: Int = Int.MAX_VALUE,
) : ContactRepository {
    val cards = mutableMapOf<CardKey, Card>()
    val requests = mutableListOf<String>()
    var beforeRequest: suspend (String) -> Unit = {}
    var beforeAnswer: suspend (String) -> Unit = {}

    /** Names of the cards the server refuses to save or delete. */
    var refuses = emptySet<String>()
    var looksUpTogether = true
    private var ids = 0

    val names: List<String> get() = cards.values.map { it.title }.sorted()

    fun put(name: String): CardKey = CardKey("ada", "a", "s${++ids}").also { cards[it] = card(name) }

    override suspend fun load() = ContactsSnapshot(emptyList(), emptyList(), hasContacts = true)

    override suspend fun create(
        book: BookKey,
        cards: List<Card>,
    ): List<ContactAnswer> =
        request("create", cards.take(limit)) { sent ->
            sent.map { card ->
                if (card.title in refuses) REFUSED else ContactAnswer(put(card.title).also { this.cards[it] = card })
            }
        }

    override suspend fun findCreated(
        book: BookKey,
        cards: List<Card>,
        ignore: Set<CardKey>,
    ): List<CardKey?>? =
        request("find", cards.take(limit)) { asked ->
            if (asked.size > 1 && !looksUpTogether) return@request null
            asked.map { card ->
                this.cards.entries
                    .firstOrNull { (key, stored) -> stored.uid == card.uid && key !in ignore }
                    ?.key
            }
        }

    override suspend fun update(
        key: CardKey,
        before: Card,
        after: Card,
    ) = request("update", listOf(after)) { cards[key] = after }

    override suspend fun delete(keys: List<CardKey>): List<ContactAnswer> {
        val sent = keys.take(limit)
        return request("delete", sent.map { cards[it] ?: card("gone") }) { found ->
            sent.zip(found).map { (key, card) ->
                if (card.title in refuses) return@map REFUSED
                cards -= key
                ContactAnswer()
            }
        }
    }

    private suspend fun <T> request(
        method: String,
        sent: List<Card>,
        answer: (List<Card>) -> T,
    ): T {
        val name = "$method ${sent.joinToString { it.title }}"
        requests += name
        beforeRequest(name)
        return answer(sent).also { beforeAnswer(name) }
    }

    companion object {
        val BOOK = BookKey("ada", "a", "b")
        private val REFUSED = ContactAnswer(refusal = ContactWriteFailure.Refused)

        /** A card whose uid comes from its [name]. */
        fun card(name: String) = Card(name = Name(full = name), uid = "urn:$name")

        fun creates(vararg names: String): List<ContactEdit.Create> =
            names.map { ContactEdit.Create(it, BOOK, card(it)) }

        fun failure(failure: ContactWriteFailure) = ContactWriteException(failure)
    }
}

internal val Card.title: String get() = name?.full.orEmpty()
