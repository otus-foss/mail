package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.isHeld

/**
 * Which waiting changes a flush puts in one request. Only neighbours in the queue share one, so the
 * changes keep their order: new cards of one book, or deletes in one account. A group the server
 * fails or refuses as a whole says nothing about its single changes, which then go one at a time.
 */
internal class ContactGroups {
    // The changes the device saved before they go, which are the only ones that may go.
    private var saved = emptySet<String>()

    // The new cards the server is known not to hold. Any other one may be there after a lost answer.
    private var absent = emptySet<String>()

    // New cards that did not get through before, so they go in groups of RETRY_BATCH.
    private var retried = emptySet<String>()

    private var askedAlone = emptySet<String>()
    private var sentAlone = emptySet<String>()

    operator fun contains(edit: ContactEdit): Boolean = edit.id in saved

    val isEmpty: Boolean get() = saved.isEmpty()

    /**
     * Begins a batch of [changes] and returns [edits] with its new cards kept as sent. The device
     * saves that before they go, so a lost answer to any of them is looked into, even after a restart.
     */
    fun start(
        changes: List<ContactEdit>,
        edits: List<ContactEdit>,
    ): List<ContactEdit> {
        saved = changes.ids()
        absent = changes.filter { it is ContactEdit.Create && it.sent == null }.ids()
        return edits.map { if (it is ContactEdit.Create && it.id in absent) it.copy(sent = it.card) else it }
    }

    fun end() {
        saved = emptySet()
        absent = emptySet()
        retried = emptySet()
        askedAlone = emptySet()
        sentAlone = emptySet()
    }

    /** Whether [edit] is a new card to look for on the server before it is sent. */
    fun mayBeStored(edit: ContactEdit): Boolean = edit is ContactEdit.Create && edit.id !in absent

    /** The first of [ready] and the ones after it that fit in the same request. */
    fun next(ready: Sequence<ContactEdit>): List<ContactEdit> {
        val first = ready.first()
        val alone = if (mayBeStored(first)) askedAlone else sentAlone
        if (first.id in alone) return listOf(first)
        return ready
            .takeWhile { it.id == first.id || (it in this && it.id !in alone && it.joins(first)) }
            .take(if (first.id in retried) RETRY_BATCH else SAVE_BATCH)
            .toList()
    }

    private fun ContactEdit.joins(first: ContactEdit): Boolean =
        when (first) {
            is ContactEdit.Create -> {
                this is ContactEdit.Create && book == first.book && mayBeStored(this) == mayBeStored(first)
            }

            is ContactEdit.Delete -> {
                this is ContactEdit.Delete &&
                    key.loginId == first.key.loginId &&
                    key.accountId == first.key.accountId
            }

            is ContactEdit.Update -> {
                false
            }
        }

    /** The server does not hold [creates], so they can go. */
    fun notStored(creates: List<ContactEdit>) {
        absent = absent + creates.ids()
        retried = retried + creates.ids()
    }

    /** The queue was read again, so any of its new cards may have been sent since it was saved. */
    fun reloaded() {
        absent = emptySet()
    }

    /**
     * The changes of [group] to set aside after its whole request failed with [failure]. Of several,
     * none is: each goes, or is looked for, on its own for the rest of the flush. After anything but a
     * refusal the server may hold the group's new cards, so they are looked for first.
     */
    fun failed(
        group: List<ContactEdit>,
        failure: ContactWriteFailure,
        tries: FailedTries,
    ): Set<String> {
        val ids = group.ids()
        if (group.size == 1) return ids.filter { tries.setsAside(it, failure) }.toSet()
        split(group)
        if (failure.outcome != SendOutcome.Answered) absent = absent - ids
        return emptySet()
    }

    /** Sends [group], or looks for its cards when they may be stored, one at a time from now on. */
    fun split(group: List<ContactEdit>) {
        if (mayBeStored(group.first())) askedAlone = askedAlone + group.ids() else sentAlone = sentAlone + group.ids()
    }
}

internal fun List<ContactEdit>.ids(): Set<String> = map { it.id }.toSet()

internal val ContactEdit.dependsOn: String? get() = (this as? ContactEdit.Delete)?.waitsFor

/** Whether the server has refused neither this change nor the one it waits for. */
internal fun ContactEdit.isReady(refused: Map<String, ContactWriteFailure>): Boolean =
    id !in refused && !isHeld(refused)

/** The changes ready to send, in order, that are not about the card of one of [passed], nor wait for one of them. */
internal fun List<ContactEdit>.readyToSend(
    refused: Map<String, ContactWriteFailure>,
    passed: List<ContactEdit>,
): Sequence<ContactEdit> =
    asSequence()
        .filter { edit -> edit.isReady(refused) && passed.none { it.key == edit.key || it.id == edit.dependsOn } }
