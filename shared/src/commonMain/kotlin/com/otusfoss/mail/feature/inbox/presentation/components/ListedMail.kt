package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.icon
import com.otusfoss.mail.core.settings.presentation.icon
import com.otusfoss.mail.feature.inbox.domain.FoundMail
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus

/** The page's [messages] so far, those it lists, [listed], and the feed's loading [status]. */
internal class LoadedMail(
    val messages: List<MailMessage>,
    val listed: ListedMail,
    val status: InboxStatus,
)

/**
 * The page's loaded [messages], the [filters] applied to them, the [category] pill they show, null
 * on a page without pills, and what the server [found] among them.
 */
internal class ListedMail(
    val messages: List<MailMessage>,
    val filters: InboxFilters,
    val category: MailCategory?,
    private val found: FoundMail? = null,
    private val searchable: SearchableMail = SearchableMail(messages),
) {
    /** The messages [search] and the filters keep, in the order they show. */
    fun matching(search: InboxSearch): List<MailMessage> = searchable.matching(search, filters, found)
}

/**
 * How many of the conversations [listed] shows for [state]'s search are unread, which the Unread
 * pill shows, or the last count while the list reloads empty. A new filter or scope empties the list
 * until mail arrives, and a count of 0 for that frame would swap the pill's count for its icon.
 */
@Composable
internal fun rememberUnreadCount(
    listed: ListedMail,
    state: InboxState,
    loading: Boolean,
): Int {
    val rows = listed.matching(state.matching)
    val count = rows.count { it.attributes.unread }
    val reloading = loading && rows.isEmpty()
    // Another page's state, such as another saved view's, starts its own count.
    val shown = remember(state) { mutableIntStateOf(count) }
    if (!reloading) SideEffect { shown.intValue = count }
    return if (reloading) shown.intValue else count
}
