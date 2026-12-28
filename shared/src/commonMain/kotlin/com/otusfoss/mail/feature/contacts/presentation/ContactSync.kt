package com.otusfoss.mail.feature.contacts.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactLinks
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import com.otusfoss.mail.feature.contacts.domain.ContactStore
import com.otusfoss.mail.feature.contacts.domain.ContactWriteException
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.domain.afterSent
import com.otusfoss.mail.feature.contacts.domain.enqueueAll
import com.otusfoss.mail.feature.contacts.domain.rekey
import com.otusfoss.mail.feature.contacts.domain.withWaiting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * How many changes a flush sends between two saves of the queue, so a large import does not
 * rewrite the whole queue for each card.
 */
internal const val SAVE_BATCH = 250

/** How [ContactSync] tells the contact list about the changes the server accepted. */
internal typealias SentChange = ((ContactsSnapshot) -> ContactsSnapshot) -> Unit

/**
 * The device's contact data, kept in [store]: changes waiting for the server, cards shown as one,
 * and duplicate pairs dismissed. Changes go to [repository] in order, and new cards or deletes that
 * follow each other share a request. Offline, the rest wait for the next [flush]; a change the server
 * refuses stays in [refused] until the user saves it elsewhere or drops it, and so does each change
 * that waits for it. A change that fails without a clear answer is passed over for that flush and set aside as
 * [ContactWriteFailure.Failing] after [MAX_TRIES] tries, so one bad card does not hold up the rest.
 * A flush saves the queue once per [SAVE_BATCH] changes and once at the end, not per change.
 */
internal class ContactSync(
    private val repository: ContactRepository,
    private val store: DeviceStore<String, String>?,
    private val scope: CoroutineScope,
) {
    var edits by mutableStateOf(emptyList<ContactEdit>())
        private set
    var refused by mutableStateOf(emptyMap<String, ContactWriteFailure>())
        private set
    var links by mutableStateOf(ContactLinks(emptyList()))
        private set
    var dismissed by mutableStateOf(emptySet<Set<CardKey>>())
        private set

    /** The server's key for each card created on the device, by the key it had until then. */
    var renamed by mutableStateOf(emptyMap<CardKey, CardKey>())
        private set

    private val sending = Mutex()

    // The changes on their way to the server, which a new change must not join.
    private var inFlight = emptySet<String>()

    private val tries = FailedTries()
    private val groups = ContactGroups()

    // Of the screen that asked last, which hears of what a flush that an earlier one started still sends.
    private var onSent: SentChange = {}
    private var onFlushed: () -> Unit = {}

    init {
        reload()
    }

    /** Reads the store again, as after an account is removed and its changes with it. */
    fun reload() {
        val saved = store?.read().orEmpty()
        edits = ContactStore.EDITS.of(saved).orEmpty()
        links = ContactLinks(ContactStore.LINKS.of(saved).orEmpty())
        dismissed =
            ContactStore.DISMISSED
                .of(saved)
                .orEmpty()
                .toSet()
        refused = refused.filterKeys { id -> edits.any { it.id == id } }
        tries.keep(edits)
        groups.reloaded()
    }

    /** Queues [changes] and saves the queue once, so a large import does not save it per card. */
    fun add(
        changes: List<ContactEdit>,
        flushed: () -> Unit = {},
        sent: SentChange,
    ) {
        val before = edits.associateBy { it.id }
        // The server may hold a card kept as sent, so its delete must go there too.
        val sentBefore = edits.filter { it is ContactEdit.Create && it.sent != null && it.id !in refused }.ids()
        val apart = if (changes.any { it is ContactEdit.Delete }) inFlight + sentBefore else inFlight
        edits = enqueueAll(edits, changes, apart)
        // A change the user revised goes again, whatever the server said of its earlier version.
        val revised = edits.filterNot { before[it.id] == it }.ids()
        refused = refused - revised
        tries.keep(edits.filterNot { it.id in revised })
        save()
        scope.launch { flush(flushed, sent) }
    }

    /**
     * Sends every waiting change it can. It stops at the first one that finds no connection, and
     * after [MAX_UNCLEAR] requests in a row fail without a clear answer, which looks like the server
     * rather than those cards. A change that failed so is passed over, with the changes that need it;
     * a group that did goes again one change at a time. [sent] runs for each request the server
     * accepted a change of, and [flushed] once at the end when there was one.
     */
    suspend fun flush(
        flushed: () -> Unit = {},
        sent: SentChange,
    ) {
        onSent = sent
        onFlushed = flushed
        if (sending.isLocked) return
        sending.withLock {
            var passed = emptyList<ContactEdit>()
            var unclearInARow = 0
            var sentAny = false
            var outcome: SendOutcome? = null
            try {
                while (outcome != SendOutcome.Offline && unclearInARow < MAX_UNCLEAR) {
                    val next = edits.readyToSend(refused, passed).firstOrNull() ?: break
                    if (next !in groups) {
                        val batch = edits.readyToSend(refused, passed).take(SAVE_BATCH).toList()
                        edits = groups.start(batch, edits)
                        save()
                    }
                    val group = groups.next(edits.readyToSend(refused, passed))
                    outcome = send(group)
                    if (outcome == SendOutcome.Unclear && group.size == 1) passed = passed + group
                    sentAny = sentAny || outcome == SendOutcome.Sent
                    unclearInARow = if (outcome == SendOutcome.Unclear) unclearInARow + 1 else 0
                }
            } finally {
                if (!groups.isEmpty) save()
                groups.end()
            }
            if (sentAny) onFlushed()
        }
    }

    /**
     * Sends [group] in one request. A change the server refuses is kept aside, and so is a single one
     * that failed [MAX_TRIES] times without a clear answer. A larger group that fails is split.
     */
    private suspend fun send(group: List<ContactEdit>): SendOutcome {
        inFlight = group.ids()
        val failure =
            try {
                return settle(repository.send(group, groups, waiting = edits))
            } catch (error: ContactWriteException) {
                error.failure
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Anything else, such as an unreadable reply, fails without a clear answer rather than crashing.
                ContactWriteFailure.Failing
            } finally {
                inFlight = emptySet()
            }
        refused = refused + groups.failed(group, failure, tries).associateWith { failure }
        return failure.outcome
    }

    /**
     * Takes the changes the server accepted out of the queue, and moves the keys of new cards, and
     * any links to them, to the server's ids. A refused change is kept aside.
     */
    private fun settle(answers: GroupAnswers): SendOutcome {
        refused = refused + answers.refused
        if (answers.accepted.isEmpty()) return SendOutcome.Answered
        val ids = answers.accepted.ids()
        val created = answers.created
        edits = edits.mapNotNull { if (it.id in ids) answers.updates[it.id] else it }
        tries.keep(edits)
        if (created.isNotEmpty()) {
            renamed = renamed + created
            edits = rekey(edits, created)
            links = ContactLinks(links.sets.map { set -> set.map { created[it] ?: it }.toSet() })
        }
        onSent { it.copy(cards = afterSent(it.cards, answers.accepted, created)) }
        return SendOutcome.Sent
    }

    /** Drops every waiting change of [key], refused or not, and the changes that wait for them. */
    fun drop(key: CardKey) {
        val gone = edits.withWaiting(edits.filter { it.key == key }.map { it.id }.toSet())
        edits = edits.filterNot { it.id in gone }
        refused = refused - gone
        tries.keep(edits)
        save()
    }

    fun link(keys: Set<CardKey>) {
        links = links.link(keys)
        save()
    }

    fun unlink(keys: Collection<CardKey>) {
        links = keys.fold(links) { all, key -> all.without(key) }
        save()
    }

    fun dismiss(keys: Set<CardKey>) {
        dismissed = dismissed + setOf(keys)
        save()
    }

    private fun save() {
        // Only these three change; the others, such as the frequent scores, stay.
        store?.update { saved ->
            saved +
                listOf(
                    ContactStore.EDITS.entry(edits),
                    ContactStore.LINKS.entry(links.sets),
                    ContactStore.DISMISSED.entry(dismissed.toList()),
                )
        }
    }
}
