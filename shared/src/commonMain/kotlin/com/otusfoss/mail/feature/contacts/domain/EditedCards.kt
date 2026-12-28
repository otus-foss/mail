package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.jscontact.Card

/**
 * [cards] as the user sees them: the server's cards with each waiting change in [edits] applied
 * in order. A change in [refused] still shows, marked with why the server refused it, so the user
 * can save it elsewhere or drop it.
 */
fun applyEdits(
    cards: List<ContactCard>,
    edits: List<ContactEdit>,
    refused: Map<String, ContactWriteFailure> = emptyMap(),
): List<ContactCard> {
    if (edits.isEmpty()) return cards
    // A delete held by a refused change waits for the user, so its card still shows.
    val stuck = edits.withWaiting(refused.keys)
    val changes =
        edits
            .withIndex()
            .filterNot { (_, edit) -> edit is ContactEdit.Create }
            .filterNot { (_, edit) -> edit is ContactEdit.Delete && edit.waitsFor in stuck }
            .groupBy { (_, edit) -> edit.key }

    fun ContactCard.changedAfter(position: Int): ContactCard? =
        changes[key]
            .orEmpty()
            .filter { it.index > position }
            .fold(this as ContactCard?) { card, (_, edit) -> card?.changedBy(edit, refused) }

    val known = cards.mapTo(mutableSetOf()) { it.key }
    val added =
        edits.mapIndexedNotNull { position, edit ->
            edit.addedCard(known, edit.syncIn(refused))?.also { known += it.key }?.changedAfter(position)
        }
    return cards.mapNotNull { it.changedAfter(position = -1) } + added
}

private fun ContactEdit.syncIn(refused: Map<String, ContactWriteFailure>): CardSync =
    refused[id]?.let(CardSync::Refused) ?: CardSync.Waiting

/** The card this change adds to the [known] ones, if any. */
private fun ContactEdit.addedCard(
    known: Set<CardKey>,
    sync: CardSync,
): ContactCard? =
    when {
        this is ContactEdit.Create -> {
            ContactCard(key, card, listOf(book), sync)
        }

        // A refused change of a card deleted elsewhere is the only copy of it left, so it still shows.
        this is ContactEdit.Update && sync is CardSync.Refused && key !in known -> {
            val left = ContactCard(key, after, emptyList(), sync)
            left.copy(books = left.booksAfter(after))
        }

        else -> {
            null
        }
    }

/** This card with [edit] applied; null once it is deleted. */
private fun ContactCard.changedBy(
    edit: ContactEdit,
    refused: Map<String, ContactWriteFailure>,
): ContactCard? {
    val sync = edit.syncIn(refused)
    return when {
        edit is ContactEdit.Update -> copy(card = edit.after, books = booksAfter(edit.after), sync = sync)
        sync is CardSync.Refused -> copy(sync = sync)
        else -> null
    }
}

/** [cards] as the server holds them once it took [edits], each of another card; [created] has the new cards' keys. */
fun afterSent(
    cards: List<ContactCard>,
    edits: List<ContactEdit>,
    created: Map<CardKey, CardKey>,
): List<ContactCard> {
    val new = edits.filterIsInstance<ContactEdit.Create>().map { it.sentCard(created.getValue(it.key)) }
    val updates = edits.filterIsInstance<ContactEdit.Update>().associateBy { it.key }
    // A card found after a lost answer may be among the loaded ones already.
    val replaced = new.map { it.key } + edits.filterIsInstance<ContactEdit.Delete>().map { it.key }
    val gone = replaced.toSet()
    return cards
        .filterNot { it.key in gone }
        .map { it.afterUpdate(updates[it.key]) } + new
}

private fun ContactCard.afterUpdate(edit: ContactEdit.Update?): ContactCard =
    if (edit == null) this else copy(card = edit.after, books = booksAfter(edit.after))

private fun ContactEdit.Create.sentCard(key: CardKey) = ContactCard(key, card.copy(id = key.cardId), listOf(book))

/** The books [after] puts this card in, in the same account; its own books when [after] does not say. */
private fun ContactCard.booksAfter(after: Card): List<BookKey> =
    after.addressBookIds
        ?.filterValues { it }
        ?.keys
        ?.map { BookKey(key.loginId, key.accountId, it) }
        ?.takeIf { it.isNotEmpty() }
        ?: books
