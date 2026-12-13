package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jscontact.Card
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import kotlinx.coroutines.test.TestScope

/** An address book with no cards whose server takes every change and saves a new card as `server`. */
internal open class StubContacts : ContactRepository {
    override suspend fun load() = ContactsSnapshot(emptyList(), emptyList(), true)

    override suspend fun create(
        book: BookKey,
        card: Card,
    ): CardKey = CardKey(book.loginId, book.accountId, "server")

    override suspend fun update(
        key: CardKey,
        before: Card,
        after: Card,
    ) = Unit

    override suspend fun delete(keys: List<CardKey>) = Unit
}

/** Syncs changes to [repository] in this scope, without a device store. */
internal fun TestScope.sync(repository: ContactRepository) = ContactSync(repository, null, this)
