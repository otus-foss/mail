package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.listing
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The rows of a list, [messages], that its screen needs to come back as it was: the open and the
 * selected ones, and those in view. The screen restores them by index or id, so after the system
 * ended the app the list must reach the last of them before it shows.
 */
class ListPlace(
    private val messages: () -> List<MailMessage>,
) {
    /** The ids of the rows in view, none at the top. */
    internal var inView: () -> List<String> = { emptyList() }

    /** The ids of the open and selected rows. */
    internal var inUse: () -> List<String> = { emptyList() }

    /** Whether the screen is at the top of its list, with no category pill, which could show only rows far down. */
    internal var atTop: () -> Boolean = { false }

    /** A row the list must reach, such as the last one a restored screen needs, until the server has answered. */
    internal var restored: String? = null

    /** The id of the last row the screen needs; null at the top with nothing open. */
    internal val last: String?
        get() {
            val ids = (inView() + inUse()).toSet()
            return messages().lastOrNull { it.id in ids }?.id ?: restored
        }

    /** Whether no row past the first page is needed: at the top, with nothing open, selected, or being restored. */
    internal val atRest: Boolean get() = last == null && atTop()

    /** Runs [show] beside the server's load, or before it when the first rows decide where a restored list stands. */
    internal suspend fun showFirst(
        load: CoroutineScope,
        show: suspend () -> Unit,
    ) {
        if (restored == null) load.launch { show() } else show()
    }

    /** What the device has of [scope], whole when it has the [restored] row past its first pages or is [searching]. */
    internal suspend fun cached(
        source: MailSource,
        scope: MailScope,
        query: MailQuery,
        searching: Boolean,
    ): InboxSnapshot {
        val first = source.cached(scope, query)
        // A search has made its list whole itself, which this must not undo.
        val row = restored.takeUnless { searching || !first.hasMore }
        if (row == null || first.holds(row)) return first
        source.showWhole(scope, query)
        val found = source.cached(scope, query).takeIf { it.holds(row) }
        if (found == null) source.showWhole(scope, query, on = false)
        return found ?: first
    }
}

/** Whether [row], an account and email id, is listed here, alone or in its conversation. */
private fun InboxSnapshot.holds(row: String): Boolean =
    messages.any { it.id == row } || messages.listing(row.substringBeforeLast('/'), row.substringAfterLast('/')) != null

/** A refresh of [scope] starts: a search's rows are old, and with [cutBy] a list that grew goes back to a page. */
internal fun FeedRows.startRefresh(
    scope: MailScope,
    cutBy: MailSource?,
) {
    poolIsOld = true
    val page = cutBy?.showWhole(scope, MailQuery(), on = false, fromStart = true) ?: return
    messages = messages.take(page)
}
