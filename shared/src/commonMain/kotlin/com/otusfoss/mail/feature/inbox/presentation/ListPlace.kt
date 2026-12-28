package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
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

    /** A row the list must reach, such as the last one a restored screen needs, until the server has answered. */
    internal var restored: String? = null

    /** The id of the last row the screen needs; null at the top with nothing open. */
    internal val last: String?
        get() {
            val ids = (inView() + inUse()).toSet()
            return messages().lastOrNull { it.id in ids }?.id ?: restored
        }

    /** Runs [show] beside the server's load, or before it when the first rows decide where a restored list stands. */
    internal suspend fun showFirst(
        load: CoroutineScope,
        show: suspend () -> Unit,
    ) {
        if (restored == null) load.launch { show() } else show()
    }

    /** What the device has of [scope], whole when its first pages lack the [restored] row. */
    internal suspend fun cached(
        source: MailSource,
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot {
        val first = source.cached(scope, query)
        if (restored == null || !first.hasMore || first.messages.any { it.id == restored }) return first
        source.showWhole(scope, query)
        return source.cached(scope, query)
    }
}
