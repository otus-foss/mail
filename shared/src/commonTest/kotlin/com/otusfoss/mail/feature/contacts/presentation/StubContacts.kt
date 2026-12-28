package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jscontact.Card
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAnswer
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import com.otusfoss.mail.feature.contacts.domain.ContactWriteException
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import kotlinx.coroutines.test.TestScope

/** An address book with no cards whose server takes every change and saves a new card as `server`. */
internal open class StubContacts : ContactRepository {
    override suspend fun load() = ContactsSnapshot(emptyList(), emptyList(), true)

    /** Saves [card], or throws a refusal for this card alone or a failure of the whole request. */
    open suspend fun create(
        book: BookKey,
        card: Card,
    ): CardKey = CardKey(book.loginId, book.accountId, "server")

    open suspend fun findCreated(
        book: BookKey,
        card: Card,
        ignore: Set<CardKey>,
    ): CardKey? = null

    override suspend fun create(
        book: BookKey,
        cards: List<Card>,
    ): List<ContactAnswer> =
        cards.map { card ->
            try {
                ContactAnswer(create(book, card))
            } catch (error: ContactWriteException) {
                if (error.failure in setOf(ContactWriteFailure.Offline, ContactWriteFailure.Failing)) throw error
                ContactAnswer(refusal = error.failure)
            }
        }

    override suspend fun findCreated(
        book: BookKey,
        cards: List<Card>,
        ignore: Set<CardKey>,
    ): List<CardKey?>? = cards.map { findCreated(book, it, ignore) }

    override suspend fun update(
        key: CardKey,
        before: Card,
        after: Card,
    ) = Unit

    override suspend fun delete(keys: List<CardKey>): List<ContactAnswer> = keys.map { ContactAnswer() }
}

/** Syncs changes to [repository] in this scope, without a device store. */
internal fun TestScope.sync(repository: ContactRepository) = ContactSync(repository, null, this)
