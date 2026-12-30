package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.FoundPerson
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.PeopleField
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.withDefaultFolders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How many messages the filter panel's draft would show. */
sealed interface FilterCount {
    data object Counting : FilterCount

    /** The source could not count them, so the button names no number. */
    data object Unknown : FilterCount

    data class Known(
        val messages: Long,
    ) : FilterCount
}

/**
 * A page's [applied] filters, which the quick pills change at once, and the filter panel's
 * [draft] while it is open, which the panel and its popups edit. Opening copies the applied
 * filters into the draft; Show applies the draft, and closing drops it. Every
 * draft change counts its messages again with [counter] in [scope], [TYPING_PAUSE_MILLIS] after
 * the last change, cancelling a count still running. The counter gets the mail scope a search
 * counts in, or null for the page's own.
 * [onApplied] hears every new applied value, so the page can load it and keep it. [senders] and
 * [recipients] search people for the panel's From and To lines with [findPeople]. Reset returns to
 * [home]: no filters, or a saved view's own.
 */
class InboxFilterState(
    applied: InboxFilters = InboxFilters(),
    private val scope: CoroutineScope? = null,
    private val counter: suspend (InboxFilters, MailScope?) -> Long? = { _, _ -> null },
    private val onApplied: (InboxFilters) -> Unit = {},
    findPeople: suspend (PeopleField, String) -> List<FoundPerson> = { _, _ -> emptyList() },
    val home: InboxFilters = InboxFilters(),
) {
    var applied by mutableStateOf(applied)
        private set

    var draft by mutableStateOf<InboxFilters?>(null)
        private set

    var count by mutableStateOf<FilterCount>(FilterCount.Unknown)
        private set

    /** The folders a search on a folder page or folder pill starts from; empty otherwise. */
    var defaultFolders by mutableStateOf<Set<FolderRef>>(emptySet())
        private set

    private var countScope: MailScope? = null

    val senders = FilterPeopleSearch(PeopleField.From, scope, findPeople)

    val recipients = FilterPeopleSearch(PeopleField.To, scope, findPeople)

    val isOpen: Boolean
        get() = draft != null

    private var counting: Job? = null

    /** Uses a search's starting [folders] and counts in its [scope]; empty and null outside search. */
    fun useSearchDefaults(
        folders: Set<FolderRef>,
        scope: MailScope?,
    ) {
        if (folders == defaultFolders && scope == countScope) return
        defaultFolders = folders
        countScope = scope
        if (isOpen) recount()
    }

    fun open() {
        draft = applied
        recount()
    }

    /** Closes the panel and forgets its changes. */
    fun close() {
        counting?.cancel()
        draft = null
        senders.clear()
        recipients.clear()
    }

    fun reset() = edit { home }

    fun edit(transform: (InboxFilters) -> InboxFilters) {
        val current = draft ?: return
        val next = transform(current)
        if (next == current) return
        draft = next
        recount()
    }

    /** Applies the draft and closes the panel. */
    fun show() {
        val current = draft
        if (current != null) update(current)
        close()
    }

    /** How many conversations [filters] would show; null while the count is not known. */
    suspend fun countOf(filters: InboxFilters): Long? =
        try {
            counter(filters.withDefaultFolders(defaultFolders), countScope)
        } catch (expected: InboxStorageException) {
            null
        }

    /** Applies [filters] at once, as a quick pill does. */
    fun update(filters: InboxFilters) {
        if (filters == applied) return
        applied = filters
        onApplied(filters)
    }

    private fun recount() {
        val filters = draft ?: return
        counting?.cancel()
        val launcher = scope
        if (launcher == null) {
            count = FilterCount.Unknown
            return
        }
        count = FilterCount.Counting
        counting =
            launcher.launch {
                delay(TYPING_PAUSE_MILLIS)
                count = countOf(filters)?.let(FilterCount::Known) ?: FilterCount.Unknown
            }
    }
}

/** The panel's Show button for this count. */
val FilterCount.showLabel: String
    get() =
        when {
            this !is FilterCount.Known -> "Show mails"
            messages == 0L -> "No mails"
            messages == 1L -> "Show 1 mail"
            else -> "Show $messages mails"
        }
