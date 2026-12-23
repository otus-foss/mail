package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.feature.inbox.domain.FoundMail

/** Loading and connection context for the inbox, separate from the messages themselves. */
data class InboxStatus(
    val connected: Boolean = false,
    val loading: Boolean = false,
    val notice: String? = null,
    /** Whether older messages remain on the server, which scrolling to the end loads. */
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    /** What the server found for the search the messages are for; null while it has not answered. */
    val found: FoundMail? = null,
) {
    /** Whether mail is still on its way, so a list without matches is not a final answer yet. */
    val fetching: Boolean get() = loading || loadingMore
}

/** [InboxFeedState]'s loading state, for an account list that is [connected]. */
fun InboxFeedState.status(connected: Boolean): InboxStatus =
    InboxStatus(connected, loading, notice, hasMore, loadingMore, found)
