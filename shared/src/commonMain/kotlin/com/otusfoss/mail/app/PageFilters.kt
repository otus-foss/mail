package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.presentation.FilterOptions
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.InboxFiltersSaver
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.filterOptions
import com.otusfoss.mail.feature.inbox.presentation.mailQuery

/** Each page's applied filters, kept while the app runs so a page shows them again after the user comes back. */
internal class PageFilters {
    private val applied = mutableMapOf<MailPage, InboxFilters>()
    private var clearing by mutableStateOf(emptySet<MailPage>())

    /** The filters [page] last applied, or else [starting]. */
    fun of(
        page: MailPage,
        starting: InboxFilters,
    ): InboxFilters = applied[page] ?: starting

    fun keep(
        page: MailPage,
        filters: InboxFilters,
    ) {
        applied[page] = filters
    }

    fun forget(page: MailPage) {
        applied -= page
    }

    /** Has [page] take off its filters, at once or when it next shows. */
    fun clear(page: MailPage) {
        clearing += page
    }

    fun clears(page: MailPage): Boolean = page in clearing

    fun cleared(page: MailPage) {
        clearing -= page
    }
}

private fun MailStates.mailQuery(filters: InboxFilters): MailQuery =
    mailQuery(filters, folders.all.accounts, accountAddresses(), mailScope.accountId?.let(::setOf))

/**
 * [page]'s filters, which start as [base] says, load [feed] again whenever they change, and count
 * the panel's draft in the mail [feed] shows.
 */
@Composable
internal fun rememberPageFilters(
    states: MailStates,
    page: MailPage,
    base: ListBase,
    feed: InboxFeedState,
): InboxFilterState {
    val scope = rememberCoroutineScope()
    // Saved too, so the filters outlast an activity recreation, which starts new state holders.
    val pageFilters = states.list.pageFilters
    var saved by rememberSaveable(page, stateSaver = InboxFiltersSaver) {
        mutableStateOf(pageFilters.of(page, base.startingFilters))
    }
    val filters =
        remember(states, page, feed) {
            InboxFilterState(
                saved,
                scope,
                counter = { draft, searchScope ->
                    states.list.filterLookups.count(searchScope ?: feed.mailScope, states.mailQuery(draft))
                },
                onApplied = {
                    pageFilters.keep(page, it)
                    saved = it
                },
                findPeople = states.list.filterLookups::findPeople,
                home = base.homeFilters,
            )
        }
    val clears = pageFilters.clears(page)
    LaunchedEffect(filters, clears) {
        if (!clears) return@LaunchedEffect
        filters.update(InboxFilters())
        pageFilters.cleared(page)
    }
    // Built here, so that everything it is made of, such as identities that load later, keys the effect.
    val query = states.mailQuery(filters.applied)
    LaunchedEffect(feed, query) { feed.query = query }
    return filters
}

/**
 * The filter choices of a page [base] names, built again when folders, accounts, colors, pins, or
 * [applied] filters change.
 */
@Composable
internal fun rememberFilterOptions(
    states: MailStates,
    base: ListBase,
    applied: InboxFilters,
): FilterOptions =
    remember(
        base.kind,
        applied,
        states.folders.all.accounts,
        states.accounts.accounts,
        states.mailScope,
        states.folders.colors.colors,
        states.behavior.behavior.sidebar.layout,
        states.behavior.behavior.list.filters,
    ) {
        filterOptions(
            states.folders.all.accounts,
            states.accountAddresses(),
            states.mailScope,
            { FolderColor.named(states.folders.colors.colorOf(it)) },
            base.kind,
            states.behavior.behavior.list.filters,
        )
    }
