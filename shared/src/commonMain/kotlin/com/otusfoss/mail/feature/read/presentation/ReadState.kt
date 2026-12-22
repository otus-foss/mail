package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.memberMailboxes
import com.otusfoss.mail.core.messages.domain.threadMailboxes
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.messages.presentation.empty
import com.otusfoss.mail.feature.read.domain.Participant

/**
 * A sheet over the Read view: the folders of the conversation, a new folder started from there, a
 * page's headers, people, or the conversation's Inbox category.
 */
sealed interface ReadSheet {
    data object Folders : ReadSheet

    data object NewFolder : ReadSheet

    data class Details(
        val message: MailMessage,
    ) : ReadSheet

    /** What the app offers for a [person] the message names, such as adding them to contacts. */
    data class Person(
        val person: MailSender,
    ) : ReadSheet

    /** Everyone a conversation names besides the user, each opening their [Person] sheet. */
    data class People(
        val people: List<Participant>,
    ) : ReadSheet

    /** Why the Inbox shows the conversation where it does, and where its sender's mail goes. */
    data object Category : ReadSheet

    /** Where the date on the strip came from, and what can be done with it. */
    data class Date(
        val dated: DatedMail,
    ) : ReadSheet

    /** Puts the date of [dated] in the calendar. */
    data class AddDate(
        val dated: DatedMail,
    ) : ReadSheet
}

/**
 * What the Read view of [row] shows: its conversation's pages, newest first, with each page's body,
 * and which parts are open. Until the conversation loads, the row's email is the only page; it
 * stands for itself alone, so a change on it never reaches the rest of the conversation.
 */
@Stable
class ReadState(
    row: MailMessage,
) {
    var pages: List<MailMessage> by mutableStateOf(
        row.shipmentPages.ifEmpty {
            listOf(row.copy(conversation = null))
        },
    )
        private set

    /** Whether the conversation's own pages have loaded, or failed to. */
    var loaded by mutableStateOf(false)
        private set

    /** Whether the server gave the pages, so that an email of the row they lack is gone. */
    private var complete by mutableStateOf(false)

    /** The emails of pages an edit reached, so that one it took away does not come back from the row. */
    private val edited = mutableSetOf<String>()

    /** The thread strip grown into the list of messages. */
    var threadOpen by mutableStateOf(false)

    /** The page's invite grown into the day it falls on. */
    var inviteOpen by mutableStateOf(false)

    var sheet by mutableStateOf<ReadSheet?>(null)

    /** Whether the conversation is muted; null until it is known. */
    var muted by mutableStateOf<Boolean?>(null)

    /** The page on screen, kept so a recreated screen returns to it once the pages load. */
    var shownId: String? = null

    /** The pictures of the pages' image attachments. */
    val thumbnails = PageThumbnails()

    /** Each page's body, and whether the user showed its remote images. */
    val bodies = PageBodies()

    /**
     * Takes the conversation's pages, with the [edits] their load may have missed; a failed or
     * empty load keeps the ones shown. [complete] is false for pages the device may lack some of.
     * Returns the index of the page that was on screen before the screen was recreated, if it is
     * still there.
     */
    fun showPages(
        found: List<MailMessage>?,
        edits: List<MailEdit> = emptyList(),
        complete: Boolean = true,
    ): Int? {
        if (!found.isNullOrEmpty()) {
            pages = found
            this.complete = complete
        }
        edits.forEach(::apply)
        loaded = true
        return pages.indexOfFirst { it.id == shownId }.takeIf { it >= 0 }
    }

    /**
     * Each email's mailboxes by Email id, newest first: the pages', and, unless the server gave
     * them, those of the [row]'s listed emails that no page is.
     */
    fun mailboxes(row: MailMessage): Map<String, Set<String>> = pagedWith(row.memberMailboxes)

    /**
     * [mailboxes] with every email of the thread the [row] knows, listed or not. The date strip
     * picks its date from these.
     */
    fun threadMailboxes(row: MailMessage): Map<String, Set<String>> = pagedWith(row.threadMailboxes)

    private fun pagedWith(listed: Map<String, Set<String>>): Map<String, Set<String>> {
        val paged = pages.filter { it.emailId.isNotEmpty() }.associate { it.emailId to it.location.mailboxIds }
        return if (complete) paged else paged.withListed(listed, gone = edited - paged.keys)
    }

    /**
     * Shows each edit of the pages' emails at once, wherever it was made, such as Mark read from
     * the list's bar; a rolled back or undone edit puts the pages back as they were.
     */
    internal val edits: EditObserver =
        object : EditObserver {
            override fun shown(edit: MailEdit) = apply(edit)

            override fun settled(
                edit: MailEdit,
                kept: Boolean,
            ) {
                if (!kept) restore(edit)
            }

            override fun reverted(edit: MailEdit) = restore(edit)
        }

    private val before = mutableMapOf<MailEdit, List<IndexedValue<MailMessage>>>()

    /** The view keeps at least one page, so an edit never drops the last. */
    private fun apply(edit: MailEdit) {
        val change = edit.page ?: return
        val hit = pages.withIndex().filter { it.value.emailId in edit.emailIds }
        if (hit.isEmpty()) return
        before[edit] = hit
        edited += hit.map { it.value.emailId }
        pages = pages.mapNotNull { if (it.emailId in edit.emailIds) change(it) else it }.ifEmpty { pages }
    }

    private fun restore(edit: MailEdit) {
        val old = before.remove(edit) ?: return
        pages =
            old.fold(pages) { list, (index, page) ->
                if (list.any { it.id == page.id }) {
                    list.map { if (it.id == page.id) page else it }
                } else {
                    list.take(index) + page + list.drop(index)
                }
            }
    }

    /** Folds the message list or the invite's day; false when neither was open. */
    fun back(): Boolean {
        if (!threadOpen && !inviteOpen) return false
        foldStrips()
        return true
    }

    fun foldStrips() {
        threadOpen = false
        inviteOpen = false
    }

    companion object {
        /** Keeps the page on screen across a recreated screen; the pages load again. */
        fun saver(row: MailMessage): Saver<ReadState, String> =
            Saver(
                save = { it.shownId },
                restore = { shown -> ReadState(row).apply { shownId = shown } },
            )
    }
}

/** The newsletter strip: before unsubscribing, after it, and after archiving the older mail too. */
enum class NewsletterStep { Subscribed, Unsubscribed, Archived }

/** How far each message's newsletter strip got, by message id, while the app runs. */
@Stable
class NewsletterSteps {
    private val steps = mutableStateMapOf<String, NewsletterStep>()

    fun of(message: MailMessage): NewsletterStep = steps[message.id] ?: NewsletterStep.Subscribed

    fun set(
        message: MailMessage,
        step: NewsletterStep,
    ) {
        steps[message.id] = step
    }
}
