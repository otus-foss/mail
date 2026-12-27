package com.otusfoss.mail.feature.contacts.presentation

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.avatar.AvatarPhotoPicker
import com.otusfoss.core.avatar.ContactAvatar
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactDraft
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactFile
import com.otusfoss.mail.feature.contacts.domain.ContactFiles
import com.otusfoss.mail.feature.contacts.domain.ContactPerson
import com.otusfoss.mail.feature.contacts.domain.ContactRepository
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.domain.ImportMode
import com.otusfoss.mail.feature.contacts.domain.ImportPlan
import com.otusfoss.mail.feature.contacts.domain.applyEdits
import com.otusfoss.mail.feature.contacts.domain.duplicates
import com.otusfoss.mail.feature.contacts.domain.notRefused
import com.otusfoss.mail.feature.contacts.domain.people
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Every login's contacts and the changes made on the device. A change shows at once and is sent in
 * the background; offline it waits, and it survives a restart through [sync]'s store. One per app.
 */
internal class ContactsState(
    private val repository: ContactRepository,
    val sync: ContactSync,
    private val scope: CoroutineScope,
    pickers: ContactPickers = ContactPickers(),
    private val frequent: FrequentContacts? = null,
    private val avatars: ContactAvatarUpdates? = null,
    /** The user's own addresses, which tell their avatar cards from other contacts. */
    val ownAddresses: () -> Set<EmailAddressKey> = { emptySet() },
) {
    var snapshot by mutableStateOf<ContactsSnapshot?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    // The server read of the running load, and whether the accounts changed since it began.
    private var reading: Job? = null
    private var stale = false
    private var dropRemoved = false

    // What the server accepted while a load ran, which that load may have read too early.
    private var accepted = emptyList<(ContactsSnapshot) -> ContactsSnapshot>()

    /** Something to tell the user once, such as a saved file. */
    var notice by mutableStateOf<String?>(null)

    /** A vCard file picked for import, waiting for the user to confirm it. */
    var importing by mutableStateOf<ContactFile?>(null)

    private val files = pickers.files

    val canTransfer: Boolean get() = files != null

    /** Picks a photo, cropped and small, or null when cancelled; null where photos cannot be picked. */
    val photoPicker: (suspend () -> ContactAvatar.Photo?)? = pickers.photos?.let { picker -> { picker.pick() } }

    /** What the next new-contact editor starts from, such as a message's sender; taken once. */
    var prefill by mutableStateOf<ContactDraft?>(null)

    /** Every custom label on the cards' addresses and numbers, so the editor can offer them again. */
    val customLabels: List<String> by derivedStateOf {
        cards
            .flatMap { card -> card.emails + card.phones }
            .mapNotNull { it.label.custom?.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    val books: List<ContactBook> get() = snapshot?.books.orEmpty()
    val writableBooks: List<ContactBook> by derivedStateOf { books.filter { it.canWrite } }

    /** The default book to save new cards in: the first login's default, else its first writable one. */
    val defaultBook: ContactBook? by derivedStateOf {
        writableBooks.firstOrNull { it.isDefault }
            ?: writableBooks.firstOrNull()
    }

    private val blobPhotos = ContactBlobPhotos(repository, scope)

    val cards: List<ContactCard> by derivedStateOf {
        applyEdits(snapshot?.cards.orEmpty().withFetchedPhotos(blobPhotos.fetched), sync.edits, sync.refused)
    }
    val people: List<ContactPerson> by derivedStateOf { people(cards, sync.links) }

    /** The [FREQUENT_SHOWN] people the user deals with most, by their best-scoring address. */
    val mostFrequent: List<ContactPerson> by derivedStateOf {
        val scores = frequent?.scores.orEmpty()
        people
            .map { person ->
                person to
                    (person.emails.maxOfOrNull { scores[EmailAddressKey(it.value).value] ?: 0.0 } ?: 0.0)
            }.filter { (_, score) -> score > 0 }
            .sortedByDescending { it.second }
            .take(FREQUENT_SHOWN)
            .map { it.first }
    }
    val groups: List<ContactCard> by derivedStateOf {
        cards.filter { it.isGroup }.sortedBy { it.displayName.lowercase() }
    }
    val duplicates by derivedStateOf { duplicates(cards, sync.links, sync.dismissed) }

    /** How many changes are waiting to reach the server, not counting refused ones. */
    val waiting: Int get() = sync.edits.notRefused(sync.refused).size

    /**
     * Loads the cards and the most frequent people again. After the accounts changed, a load still
     * running read them as they were, so its read is dropped and it starts over, without the cards
     * of a login that is gone.
     */
    fun refresh(accountsChanged: Boolean = false) {
        if (accountsChanged) {
            stale = loading
            dropRemoved = true
            reading?.cancel()
        }
        frequent?.refresh()
        loadCards()
    }

    /**
     * Loads every login's cards again, without the frequent people, which read mail. Before the
     * first load, the cards the device kept show at once, and stay when the servers cannot be reached.
     */
    fun loadCards() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                if (snapshot == null) repository.cached()?.let(::show)
                do {
                    stale = false
                    val read = launch { read() }
                    reading = read
                    read.join()
                    sync.flush(::flushed, ::sent)
                } while (stale)
            } finally {
                loading = false
            }
        }
    }

    private suspend fun read() {
        if (dropRemoved) {
            dropRemoved = false
            // The device keeps contacts of signed-in logins only.
            val kept = repository.cached()
            snapshot = snapshot?.keeping(kept)
        }
        accepted = emptyList()
        val loaded = repository.load()
        if (!stale) show(accepted.fold(loaded) { shown, change -> change(shown) })
    }

    private fun show(loaded: ContactsSnapshot) {
        snapshot = loaded
        blobPhotos.fetch(loaded.cards)
        avatars?.shown(loaded)
    }

    /** Asks for a vCard file and holds it in [importing] for the import sheet. */
    fun pickImport() {
        val picker = files ?: return
        scope.launch { importing = picker.pick() }
    }

    fun import(
        plan: ImportPlan,
        mode: ImportMode,
    ) {
        sync.add(plan.edits(mode, id = ::newId, uid = ::newUid), ::flushed, ::sent)
        importing = null
    }

    /** Saves [cards] as one vCard file in the downloads. */
    fun export(cards: List<ContactCard>) {
        val destination = files ?: return
        scope.launch {
            val name = if (cards.size == 1) "${cards.single().displayName}.vcf" else "Contacts.vcf"
            val what = if (cards.size == 1) "contact file" else "contacts file"
            notice = if (destination.save(name, cards.map { it.card })) "Saved $what" else "Couldn’t save the $what"
        }
    }

    /** Queues [edit]: it shows at once and goes to the server once it is reachable. */
    fun send(edit: ContactEdit) = sync.add(listOf(edit), ::flushed, ::sent)

    /** Keeps the device's view in step with a change the server accepted. */
    private fun sent(update: (ContactsSnapshot) -> ContactsSnapshot) {
        if (loading) accepted = accepted + update
        snapshot?.let { snapshot = update(it) }
    }

    /** Brings the avatars mail shows in step once a flush sent its changes, not once per card. */
    private fun flushed() {
        snapshot?.let { avatars?.shown(it) }
    }
}

/** What this holds of the logins [other] holds; nothing when [other] is null. */
private fun ContactsSnapshot.keeping(other: ContactsSnapshot?): ContactsSnapshot {
    val cardLogins = other?.cards.orEmpty().map { it.key.loginId }
    val kept = (other?.books.orEmpty().map { it.key.loginId } + cardLogins).toSet()
    return copy(books = books.filter { it.key.loginId in kept }, cards = cards.filter { it.key.loginId in kept })
}

/** How many of the most frequent people the list shows above everyone. */
internal const val FREQUENT_SHOWN = 4

@OptIn(ExperimentalUuidApi::class)
internal fun newId(): String = Uuid.random().toString()

@OptIn(ExperimentalUuidApi::class)
internal fun newUid(): String = "urn:uuid:${Uuid.random()}"

/** What the platform lets contacts pick and save: vCard [files] and avatar [photos]; null where it cannot. */
internal class ContactPickers(
    val files: ContactFiles? = null,
    val photos: AvatarPhotoPicker? = null,
)
