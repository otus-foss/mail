package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactPerson

internal fun ContactsState.book(key: BookKey): ContactBook? = books.firstOrNull { it.key == key }

internal fun ContactsState.card(key: CardKey): ContactCard? = cards.firstOrNull { it.key == key }

/** Whether the user can change [card]: every book that holds it allows changes. */
internal fun ContactsState.canWrite(card: ContactCard): Boolean = card.books.all { book(it)?.canWrite == true }

/** Whether the user can change every one of [cards]. */
internal fun ContactsState.canWriteAll(cards: List<ContactCard>): Boolean = cards.all { canWrite(it) }

/** [key], or the server's key once a card made on the device has one, so its page stays open. */
internal fun ContactsState.current(key: CardKey): CardKey = sync.renamed[key] ?: key

/** The person [key]'s card belongs to, joined with any card shown as one with it. */
internal fun ContactsState.person(key: CardKey): ContactPerson? =
    people.firstOrNull { person -> person.cards.any { it.key == key } }

/** Group cards whose members include [card]. */
internal fun ContactsState.groupsOf(card: ContactCard): List<ContactCard> =
    groups.filter { group -> memberCards(group).any { it.key == card.key } }

internal fun ContactsState.members(group: ContactCard): List<ContactPerson> {
    val named = memberCards(group).map { it.key }.toSet()
    return people.filter { person -> person.cards.any { it.key in named } }
}

/** Cards with [label] on an address or number, compared without case. */
internal fun ContactsState.withLabel(label: String): List<ContactCard> =
    cards.filter { card -> (card.emails + card.phones).any { it.label.custom.equals(label, ignoreCase = true) } }

/** Cards that list [address], compared without case. */
internal fun ContactsState.withAddress(address: String): List<ContactCard> =
    cards.filter { card -> card.emails.any { it.value.equals(address, ignoreCase = true) } }
