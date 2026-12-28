package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.presentation.label
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.placedIn
import com.otusfoss.mail.feature.inbox.domain.withPicksOf
import com.otusfoss.mail.feature.inbox.presentation.components.accountName
import com.otusfoss.mail.feature.inbox.presentation.components.dateValue
import com.otusfoss.mail.feature.inbox.presentation.components.folderFilterLabel
import com.otusfoss.mail.feature.inbox.presentation.components.receivedInLabel

/**
 * What this page shows under [filters] and [state]'s search, as a view named after them. Null while
 * nothing narrows the page beyond its own filters, while its folders are still loading, and where a
 * view cannot hold what the page shows: a search of several accounts, because a view's filters hold
 * one, and two choices of days that one range cannot say.
 */
internal fun InboxContext.viewToSave(
    filters: InboxFilters,
    home: InboxFilters,
    state: InboxState,
    dateFormatter: DateFormatter,
): SavedView? {
    val search = state.search
    val picked = filters.withPicksOf(search) ?: return null
    val changed = filters != home || search != defaultSearch
    val pageFolders = ownFolders
    val known = filterOptions.kind.spansFolders || pageFolders.isNotEmpty() || picked.hasFolderOverride
    val everywhere = state.searching && filterOptions.kind == ListKind.Inbox
    val view =
        SavedView(
            SavedView.newId(),
            viewName(picked, search.query, dateFormatter),
            picked.placedIn(pageFolders, everywhere),
            search.query.trim(),
            search.field,
        )
    val narrows = picked.activeCount > 0 || view.query.isNotEmpty()
    return view.takeIf { changed && narrows && known && search.accounts.size <= 1 }
}

/** The folders the page holds. A view's page has none of its own: its filters name them, or it is on the Inbox. */
private val InboxContext.ownFolders: Set<FolderRef>
    get() = if (filterOptions.kind == ListKind.View && folderPill == null) emptySet() else searchFolders

/** The first few of the page's filters as its pills name them, such as "Unread, Attachments". */
private fun InboxContext.viewName(
    filters: InboxFilters,
    query: String,
    dateFormatter: DateFormatter,
): String {
    val own = filters.sentTo.map { it.address }
    val folder =
        when {
            filters.hasFolderOverride -> folderFilterLabel(filters, filterOptions)

            // Conversations is a filter too, so it names itself.
            ownFolders.isEmpty() || filterOptions.kind == ListKind.Conversations -> null

            else -> title
        }
    return buildList {
        add(query.trim().ifEmpty { null })
        add(filters.status.takeIf { it != ReadStatus.All }?.label)
        addAll(filters.quick.sortedBy { it.ordinal }.map { it.label })
        addAll(filters.types.sortedBy { it.ordinal }.map { it.label })
        addAll(filters.from.map { it.label })
        addAll((own + filters.to).map { "To $it" })
        add(filters.receivedInLabel.takeIf { filters.receivedIn != RecipientField.Default })
        add(filters.account?.let(filterOptions::accountName))
        add(folder)
        add(filters.date.takeIf { it != DateFilter.Any }?.let { dateValue(it, dateFormatter) })
        add(filters.size.takeIf { it != SizeFilter.Any }?.label)
    }.filterNotNull()
        .take(NAME_PARTS)
        .joinToString(", ")
}

/** Enough filters to tell views apart in a sidebar row. */
private const val NAME_PARTS = 3
