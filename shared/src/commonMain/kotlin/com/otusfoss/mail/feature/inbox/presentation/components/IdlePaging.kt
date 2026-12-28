package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.NextPage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * Loads older mail with [onLoadMore] while the list is [empty], which has no end to scroll to: every
 * loaded row left it, or the search finds none of them. [shown] is what the list matches, and a new
 * one starts the page count again; see [IdlePaging].
 */
@Composable
internal fun LoadMoreWhenEmpty(
    empty: Boolean,
    shown: Any,
    status: InboxStatus,
    onLoadMore: () -> Unit,
) {
    val paging = remember(shown) { IdlePaging() }
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(paging, empty, status) {
        if (!status.loadingMore) paging.settle(if (empty) 0 else 1)
        if (empty && status.canLoadMore) paging.load(0) { load() }
    }
}

/**
 * Loads the next page at once when the user scrolls away from the end of [listState] and back while
 * it waits after a failure; see [NextPage].
 */
@Composable
internal fun LoadMoreOnReturn(
    listState: LazyListState,
    status: InboxStatus,
    onLoadMore: () -> Unit,
) {
    val waiting by rememberUpdatedState(status.loadingMore)
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward }
            .distinctUntilChanged()
            .drop(1)
            .filter { below -> !below && waiting }
            .collect { load() }
    }
}

/**
 * Counts the pages in a row that added no rows to a list that shows only its share of them, and
 * stops loading after [MAX_IDLE_PAGES], so a quiet category or a search without a hit does not page
 * through the whole mailbox. A page that adds rows starts the count again.
 */
internal class IdlePaging {
    private var idle = 0
    private var loadedFrom: Int? = null

    /** Loads the next page with [onLoadMore], unless too many pages in a row added nothing. */
    fun load(
        shown: Int,
        onLoadMore: () -> Unit,
    ) {
        if (idle >= MAX_IDLE_PAGES) return
        loadedFrom = shown
        onLoadMore()
    }

    /** A load ended with [shown] rows in the list. */
    fun settle(shown: Int) {
        val start = loadedFrom ?: return
        loadedFrom = null
        idle = if (shown > start) 0 else idle + 1
    }

    private companion object {
        const val MAX_IDLE_PAGES = 3
    }
}
