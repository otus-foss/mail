package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.threadKey
import com.otusfoss.mail.core.reminders.domain.unreminded
import com.otusfoss.mail.feature.inbox.domain.FoundMail
import com.otusfoss.mail.feature.inbox.domain.InboxSearch

/**
 * The rows a feed shows, with the changes made to them on the device, and the lists it showed
 * before. [mailScope] is what the feed shows now, and [request] the number of its newest load.
 * [recent] outlives the feed when the app shares it.
 */
internal class FeedRows(
    private val mailScope: () -> MailScope,
    private val request: () -> Int,
    val recent: RecentLists,
) {
    var messages by mutableStateOf(emptyList<MailMessage>())
    val pending = PendingChanges()

    /** Whether a search's rows are from before its filters or a refresh, so the next ones replace them. */
    var poolIsOld = false

    /** The conversations of the last list shown, to tell them from those a search added; null before one shows. */
    private var listedThreads: Set<String>? = null

    /** The shown rows that the list holds, without the ones only a search found. */
    val listed: List<MailMessage>
        get() = listedThreads?.let { threads -> messages.filter { it.threadKey in threads } } ?: messages

    /** Whether the shown rows are still those of the query before, which need not match what loads. */
    private var carried = false

    /** Says that the shown rows are not of the list that loads next, as under a new scope or filter. */
    fun startList(poolIsOld: Boolean) {
        listedThreads = null
        carried = false
        this.poolIsOld = poolIsOld
    }

    /** Shows [known], rows that match what loads next; without any, the rows of before stay until it answers. */
    fun carry(known: List<MailMessage>?) {
        carried = known == null
        messages = known ?: messages
    }

    /**
     * Shows the [list] that [load] gave, and the conversations the server [found] besides it. A
     * [partial] one keeps the rows of what loads that are shown past its end; see [withShownBeyond].
     */
    fun showList(
        list: List<MailMessage>,
        load: FeedLoad,
        found: FoundMail?,
        partial: Boolean,
    ) {
        val before = if (carried) emptyList() else listed
        val whole = if (partial) list.withShownBeyond(before, load.query.filters.sort) else list
        val edited = pending.publish(whole, load.number, load.scope)
        messages = edited.withOthers(of(found), found?.search, found?.threads.orEmpty())
        recent.keep(load.scope, load.query, edited)
        listedThreads = whole.map { it.threadKey }.toSet()
        carried = false
        poolIsOld = false
    }

    /** Shows [incoming], what [load] read of the mail for the [asked] search, with the rows the search keeps. */
    fun showPool(
        incoming: List<MailMessage>,
        load: FeedLoad,
        found: FoundMail?,
        asked: InboxSearch?,
    ) {
        val threads = found?.takeIf { asked != null && it.appliesTo(asked) }?.threads.orEmpty()
        messages = pending.publish(incoming.withOthers(kept(found), asked, threads), load.number, load.scope)
    }

    private fun of(found: FoundMail?): List<MailMessage> = messages.filter { it.threadKey in found?.threads.orEmpty() }

    /** The rows a search keeps as more arrive: all of them, or once they are old, only those [found]. */
    fun kept(found: FoundMail?): List<MailMessage> {
        val kept = if (poolIsOld) of(found) else messages
        poolIsOld = false
        return kept
    }

    /**
     * The shown rows a search of [scope] starts with. A search of all mail places them by when they
     * arrived, not by a reminder, as it does the ones it finds.
     */
    fun coveredBy(scope: MailScope): List<MailMessage> =
        when (scope) {
            mailScope() -> messages
            MailScope.AllMail -> messages.filterNot { it.location.mailboxRole?.isBin == true }.map { it.unreminded() }
            else -> emptyList()
        }

    /** Shows [transform] of the row [id] until rolled back, which applies [undo]; see [FeedEdits]. */
    fun change(
        id: String,
        transform: (MailMessage) -> MailMessage,
        undo: (MailMessage) -> MailMessage,
    ): LocalChange {
        val edited = { list: List<MailMessage> -> list.map { if (it.id == id) transform(it) else it } }
        messages = edited(messages)
        recent.edit(edited)
        return tracked(pending.add(id, scope = null, edit = transform)) {
            messages = messages.map { if (it.id == id) undo(it) else it }
        }
    }

    /** Takes the row [id] off the list until rolled back; see [FeedEdits]. */
    fun remove(id: String): LocalChange {
        val before = messages.firstOrNull { it.id == id }
        val previousScope = mailScope()
        messages = messages.filterNot { it.id == id }
        val putBack = recent.remove(previousScope, id, everywhere = true)
        return tracked(pending.add(id, previousScope) { null }) {
            putBack()
            // Put it back after the server refused the move, unless a reload already did.
            if (mailScope() == previousScope && before != null && messages.none { it.id == before.id }) {
                messages = messages + before
            }
        }
    }

    /**
     * The pending change [key] as a [LocalChange]: confirming keeps it until the load after the
     * newest one now; rolling back drops it.
     */
    private fun tracked(
        key: Int,
        rollBack: () -> Unit,
    ) = LocalChange(
        onConfirm = { pending.confirm(key, request()) },
        onRollBack = {
            pending.drop(key)
            rollBack()
        },
    )
}
