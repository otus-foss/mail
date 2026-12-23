package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.memberMailboxes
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

    /** The line grown over the page, if any. */
    internal var grown by mutableStateOf<GrownReadLine?>(null)

    /** The lines the user opened in place, such as a page's files. */
    internal val openLines = OpenLines()

    /** The pages whose code the user copied since the mail opened, which keep it with its next step. */
    internal val copiedCodes = mutableStateSetOf<String>()

    private val scrolls = mutableMapOf<String, PageScroll>()

    /** Where [page] is scrolled to. */
    internal fun scroll(page: MailMessage): PageScroll = scrolls.getOrPut(page.id, ::PageScroll)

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
     * empty load keeps the ones shown. Returns the index of the page that was on screen before the
     * screen was recreated, if it is still there.
     */
    fun showPages(
        found: List<MailMessage>?,
        edits: List<MailEdit> = emptyList(),
    ): Int? {
        if (!found.isNullOrEmpty()) pages = found
        edits.forEach(::apply)
        loaded = true
        return pages.indexOfFirst { it.id == shownId }.takeIf { it >= 0 }
    }

    /** Each email's mailboxes by Email id: the loaded pages', else the [row]'s listed emails'. */
    fun mailboxes(row: MailMessage): Map<String, Set<String>> =
        if (loaded) {
            pages.filter { it.emailId.isNotEmpty() }.associate { it.emailId to it.location.mailboxIds }
        } else {
            row.memberMailboxes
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

    /** Folds the grown line; false when none was open. */
    fun back(): Boolean {
        if (grown == null) return false
        grown = null
        return true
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

/**
 * The line that covers the page while it is open: which [kind], and the [top] it grows from, in pixels
 * from the window's top.
 */
internal data class GrownReadLine(
    val kind: Kind,
    val top: Float,
) {
    enum class Kind { History, Invite }
}

/** A line that opens in place and pushes the text down. */
internal enum class PageLine { Files, PinnedFiles, Parcel, Delivery }

/** Which lines are open, by the message or conversation they belong to. */
@Stable
internal class OpenLines {
    private val open = mutableStateListOf<Pair<String, PageLine>>()

    fun isOpen(
        id: String,
        line: PageLine,
    ): Boolean = (id to line) in open

    fun toggle(
        id: String,
        line: PageLine,
    ) {
        if (!open.remove(id to line)) open += id to line
    }

    fun close(
        id: String,
        line: PageLine,
    ) {
        open.remove(id to line)
    }
}

/** The mails whose one-time code the user copied, while the app runs, so a reopened one no longer leads with it. */
@Stable
class CopiedCodes {
    private val ids = mutableStateSetOf<String>()

    operator fun contains(message: MailMessage): Boolean = message.id in ids

    operator fun plusAssign(message: MailMessage) {
        ids += message.id
    }
}
