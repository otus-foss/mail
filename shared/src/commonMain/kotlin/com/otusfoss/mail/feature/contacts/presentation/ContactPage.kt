package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAddress
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactPerson
import com.otusfoss.mail.feature.contacts.domain.ContactValue

/**
 * What one contact page shows: the [card] it opened, the [person] that card belongs to, or a
 * group's [members]. The bar, body, and sheets all read it, so they agree on one snapshot.
 */
internal class ContactPage(
    val card: ContactCard,
    val person: ContactPerson?,
    val members: List<ContactPerson>,
    val writable: Boolean,
) {
    /** The person's name, or the card's when it belongs to no person, as for a group. */
    val name: String = person?.name ?: card.displayName

    /** The person's addresses, preferred first; none for a group. */
    val emails: List<ContactValue> = person?.emails.orEmpty()

    /** Every card the page stands for, so Export and Delete reach all of them. */
    val cards: List<ContactCard> = person?.cards ?: listOf(card)

    /** Who Write addresses: each member's first address for a group, else the preferred one. */
    val recipients: List<ContactAddress> =
        if (card.isGroup) members.mapNotNull { it.preferredAddress } else listOfNotNull(person?.preferredAddress)
}

/**
 * Whether [key] has a refused edit to discard, which shows the server's card again. A new card and a
 * refused delete have other ways out.
 */
internal fun ContactsState.canDiscard(key: CardKey): Boolean =
    sync.edits.any { it is ContactEdit.Update && it.key == key && it.id in sync.refused } &&
        snapshot?.cards.orEmpty().any { it.key == key }

/** The page for [card], opened by [key]; it can change only when every book holding it allows it. */
internal fun ContactsState.contactPage(
    key: CardKey,
    card: ContactCard,
): ContactPage {
    val person = person(key)
    return ContactPage(
        card = card,
        person = person,
        members = if (card.isGroup) members(card) else emptyList(),
        writable = canWriteAll(person?.cards ?: listOf(card)),
    )
}
