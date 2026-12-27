package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.CardKind
import com.otusfoss.core.jscontact.Name
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactPerson

/** A new group named [name] in [book] holding [members]. */
internal fun ContactsState.createGroup(
    name: String,
    book: BookKey,
    members: List<ContactCard> = emptyList(),
): CardKey {
    val group =
        Card(
            kind = CardKind.Group,
            uid = newUid(),
            name = Name(full = name.trim()),
            members = members.mapNotNull { it.card.uid }.associateWith { true }.takeIf { it.isNotEmpty() },
        )
    val created = ContactEdit.Create(newId(), book, group)
    send(created)
    return created.key
}

/** Adds [cards] to [group]. Cards without a uid cannot be members, so they stay out. */
internal fun ContactsState.addToGroup(
    group: ContactCard,
    cards: List<ContactCard>,
) {
    val members = group.card.members.orEmpty() + cards.mapNotNull { it.card.uid }.associateWith { true }
    update(group, group.card.copy(members = members))
}

/**
 * Names the card with [uid] in place of the [removed] cards in every group the user may change, so
 * merging keeps the person there. Each change waits for the one before, the first for [after], so
 * the cards are only removed once all of them went through. Returns the last one to wait for.
 */
internal fun ContactsState.replaceInGroups(
    removed: List<ContactCard>,
    uid: String,
    after: String?,
): String? {
    val gone = removed.map { it.key }.toSet()
    return groups
        .filter { canWrite(it) }
        .fold(after) { last, group ->
            val members = group.card.members.orEmpty()
            val left =
                memberCards(group)
                    .groupBy { it.card.uid }
                    .filterValues { found -> found.all { it.key in gone } }
                    .keys
            val replaced = if (left.isEmpty()) members else members.filterKeys { it !in left } + (uid to true)
            if (replaced == members) {
                last
            } else {
                send(ContactEdit.Update(newId(), group.key, group.card, group.card.copy(members = replaced), last))
                sync.edits.lastOrNull { it.key == group.key }?.id
            }
        }
}

/**
 * The cards [group]'s members name. A uid the group's own account holds means that card, not one
 * with the same uid in another account.
 */
internal fun ContactsState.memberCards(group: ContactCard): List<ContactCard> {
    val uids = group.members
    return cards
        .filter { it.card.uid in uids }
        .groupBy { it.card.uid }
        .values
        .flatMap { found ->
            found
                .filter { it.key.loginId == group.key.loginId && it.key.accountId == group.key.accountId }
                .ifEmpty { found }
        }
}

/** Takes [person]'s cards out of [group]; the cards themselves stay. */
internal fun ContactsState.removeFromGroup(
    group: ContactCard,
    person: ContactPerson,
) {
    val uids = person.cards.mapNotNull { it.card.uid }.toSet()
    val members =
        group.card.members
            .orEmpty()
            .filterKeys { it !in uids }
            .takeIf { it.isNotEmpty() }
    update(group, group.card.copy(members = members))
}

/** Gives [group] a new [name]. */
internal fun ContactsState.renameGroup(
    group: ContactCard,
    name: String,
) = update(group, group.card.copy(name = Name(full = name.trim())))
