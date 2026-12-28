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

/** [edits] with [added] queued in order, as [enqueue] adds each. */
fun enqueueAll(
    edits: List<ContactEdit>,
    added: List<ContactEdit>,
    sending: Set<String> = emptySet(),
): List<ContactEdit> {
    val keys = edits.mapTo(mutableSetOf()) { it.key }
    // Changes of cards with nothing waiting only go to the end, so an import does not search for each.
    if (added.all { keys.add(it.key) }) return edits + added
    return added.fold(edits) { queued, edit -> enqueue(queued, edit, sending) }
}

/**
 * [edits] with [edit] added, folded into a waiting change of the same card so the server sees one
 * change per card: an update of a card not sent yet changes its creation, a second update keeps
 * the first one's starting point, and deleting a card not sent yet drops it entirely. A change
 * that waited for one dropped so goes with it, or a merge never saved loses the other cards.
 * The changes [sending] names are on their way to the server, or may be there, so [edit] waits
 * after them instead of joining one.
 */
private fun enqueue(
    edits: List<ContactEdit>,
    edit: ContactEdit,
    sending: Set<String>,
): List<ContactEdit> {
    val sent = edits.firstOrNull { it is ContactEdit.Create && it.key == edit.key && it.id in sending }
    if (sent != null && edit is ContactEdit.Delete) {
        // The server may have the new card, so its delete goes there, but nothing that waited for the card does.
        return edits.withoutWaitingFor(sent).filterNot { it.key == edit.key && it != sent } + edit
    }
    val earlier = edits.lastOrNull { it.key == edit.key }?.takeIf { it.id !in sending }
    val created = earlier as? ContactEdit.Create
    // An update that waits for another change stays apart, or it would be sent before that change.
    val revised = (earlier as? ContactEdit.Update)?.takeIf { it.waitsFor == null }
    val update = (edit as? ContactEdit.Update)?.takeIf { it.waitsFor == null }
    return when {
        created != null && update != null -> {
            edits.map { if (it == created) created.copy(card = update.after) else it }
        }

        created != null && edit is ContactEdit.Delete -> {
            edits.without(created).filterNot { it.key == edit.key }
        }

        revised != null && update != null -> {
            edits.map { if (it == revised) revised.copy(after = update.after) else it }
        }

        revised != null && edit is ContactEdit.Delete -> {
            edits.without(revised) + edit
        }

        else -> {
            edits + edit
        }
    }
}

/** The changes without [change] and those that wait for it. */
private fun List<ContactEdit>.without(change: ContactEdit): List<ContactEdit> =
    withoutWaitingFor(change).filterNot { it.id == change.id }

/** The changes without those that wait for [change]. */
private fun List<ContactEdit>.withoutWaitingFor(change: ContactEdit): List<ContactEdit> {
    val waiting = withWaiting(setOf(change.id)) - change.id
    return filterNot { it.id in waiting }
}

/** [edits] pointed at the server's keys where they name a card by the key it had before; [created] maps them. */
fun rekey(
    edits: List<ContactEdit>,
    created: Map<CardKey, CardKey>,
): List<ContactEdit> =
    edits.map { edit ->
        val key = created[edit.key]
        when {
            key == null -> edit
            edit is ContactEdit.Update -> edit.copy(key = key)
            edit is ContactEdit.Delete -> edit.copy(key = key)
            else -> edit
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
