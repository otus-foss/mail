package com.otusfoss.mail.feature.contacts.domain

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
    return if (sent != null && edit is ContactEdit.Delete) {
        // The server may have the new card, so its delete goes there, but nothing that waited for the card does.
        edits.withoutWaitingFor(sent).filterNot { it.key == edit.key && it != sent } + edit
    } else {
        edits.foldedInto(edits.lastOrNull { it.key == edit.key }?.takeIf { it.id !in sending }, edit)
    }
}

/** These changes with [edit] folded into [earlier], the last change of its card, or added where that cannot be. */
private fun List<ContactEdit>.foldedInto(
    earlier: ContactEdit?,
    edit: ContactEdit,
): List<ContactEdit> {
    val created = earlier as? ContactEdit.Create
    // An update that waits for another change stays apart, or it would be sent before that change.
    val revised = (earlier as? ContactEdit.Update)?.takeIf { it.waitsFor == null }
    val update = (edit as? ContactEdit.Update)?.takeIf { it.waitsFor == null }
    return when {
        created != null && update != null -> {
            map { if (it == created) created.copy(card = update.after) else it }
        }

        created != null && edit is ContactEdit.Delete -> {
            without(created).filterNot { it.key == edit.key }
        }

        revised != null && update != null -> {
            map { if (it == revised) revised.copy(after = update.after) else it }
        }

        revised != null && edit is ContactEdit.Delete -> {
            without(revised) + edit
        }

        else -> {
            this + edit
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
