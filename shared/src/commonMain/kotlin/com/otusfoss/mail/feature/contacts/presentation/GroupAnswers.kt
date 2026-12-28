package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAnswer
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure

/** The server's [answers] to a group of changes, and the [updates] that wait in the place of an accepted one, by id. */
internal class GroupAnswers(
    private val answers: List<Pair<ContactEdit, ContactAnswer>>,
    val updates: Map<String, ContactEdit> = emptyMap(),
) {
    val accepted: List<ContactEdit> =
        answers.filter { (_, answer) -> answer.refusal == null }.map { (edit, _) -> edit }

    val refused: Map<String, ContactWriteFailure>
        get() = answers.mapNotNull { (edit, answer) -> answer.refusal?.let { edit.id to it } }.toMap()

    /** The server's key for each new card, by the key it had until then. */
    val created: Map<CardKey, CardKey> =
        answers.mapNotNull { (edit, answer) -> answer.created?.let { edit.key to it } }.toMap()
}

/** Sends [group], which [groups] put together, after looking for the new cards an earlier try may have stored. */
internal suspend fun ContactRepository.send(
    group: List<ContactEdit>,
    groups: ContactGroups,
    waiting: List<ContactEdit>,
): GroupAnswers =
    when (val first = group.first()) {
        is ContactEdit.Create -> {
            sendCreates(group.filterIsInstance<ContactEdit.Create>(), groups, waiting)
        }

        is ContactEdit.Update -> {
            update(first.key, first.before, first.after)
            GroupAnswers(listOf(first to ContactAnswer()))
        }

        is ContactEdit.Delete -> {
            GroupAnswers(group.zip(delete(group.map { it.key })))
        }
    }

private suspend fun ContactRepository.sendCreates(
    creates: List<ContactEdit.Create>,
    groups: ContactGroups,
    waiting: List<ContactEdit>,
): GroupAnswers {
    val book = creates.first().book
    if (groups.mayBeStored(creates.first())) {
        val found = findStored(creates, groups, waiting)
        // The cards that are not there go together next; a single one goes at once.
        if (creates.size > 1 || found.accepted.isNotEmpty()) return found
    }
    return GroupAnswers(creates.zip(create(book, creates.map { it.card })))
}

/**
 * Looks for [creates] on the server, where a try whose answer was lost may have stored them. A card
 * that is there counts as sent, and a change made to it since then waits as an update. The lookup
 * skips the cards of the other [waiting] edits.
 */
private suspend fun ContactRepository.findStored(
    creates: List<ContactEdit.Create>,
    groups: ContactGroups,
    waiting: List<ContactEdit>,
): GroupAnswers {
    val tried = creates.map { it.copy(card = it.sent ?: it.card) }
    val found = findCreated(creates.first().book, tried.map { it.card }, ignore = waiting.map { it.key }.toSet())
    if (found == null) {
        groups.split(creates)
        return GroupAnswers(emptyList())
    }
    val answers = tried.zip(found)
    groups.notStored(answers.filter { (_, key) -> key == null }.map { (edit, _) -> edit })
    return GroupAnswers(
        answers.mapNotNull { (edit, key) -> key?.let { edit to ContactAnswer(it) } },
        updates =
            creates
                .zip(found)
                .mapNotNull { (edit, key) -> key?.let(edit::changeSinceSent) }
                .associateBy { it.id },
    )
}

/** What the user changed on this card since a try sent it, for the server's card [stored]; null when nothing. */
private fun ContactEdit.Create.changeSinceSent(stored: CardKey): ContactEdit.Update? {
    val before = sent?.takeIf { it != card } ?: return null
    return ContactEdit.Update(id, stored, before.copy(id = stored.cardId), card.copy(id = stored.cardId))
}
