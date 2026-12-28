package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery

/**
 * The last [size] lists feeds showed, by scope and query. Going back to one, such as by removing
 * the filter just added or opening Trash again, shows it at once while the device's copy and the
 * server catch up, since reading the device's copy takes a noticeable moment. It holds mail in
 * memory only, and [clear] drops it when accounts change.
 */
class RecentLists(
    private val size: Int = 8,
) {
    private var lists = emptyList<Pair<Pair<MailScope, MailQuery>, List<MailMessage>>>()

    // The kept lists a row was filed out of from elsewhere, so what they hold may not be all there is.
    private var outdated = emptySet<Pair<MailScope, MailQuery>>()

    /** Whether the kept list of [scope] and [query] needs the device's copy read again as it shows. */
    internal fun isOutdated(
        scope: MailScope,
        query: MailQuery,
    ) = scope to query in outdated

    internal fun of(
        scope: MailScope,
        query: MailQuery,
    ): List<MailMessage>? = lists.firstOrNull { it.first == scope to query }?.second

    internal fun keep(
        scope: MailScope,
        query: MailQuery,
        messages: List<MailMessage>,
    ) {
        val key = scope to query
        outdated = outdated - key
        lists = (listOf(key to messages) + lists.filterNot { it.first == key }).take(size)
    }

    /**
     * Takes the row [id] off every kept list of [scope], which it left, and returns what puts it
     * back, as when the server refuses. With [everywhere], as when a search files it, the lists of
     * other scopes drop it too and are [isOutdated], since the device's copy knows where it still is.
     */
    internal fun remove(
        scope: MailScope,
        id: String,
        everywhere: Boolean = false,
    ): () -> Unit {
        val taken =
            lists
                .filter { (key) -> everywhere || key.first == scope }
                .mapNotNull { (key, messages) ->
                    messages.withIndex().firstOrNull { it.value.id == id }?.let { key to it }
                }.toMap()
        lists = lists.map { (key, messages) -> key to messages.filterNot { key in taken && it.id == id } }
        outdated = outdated + taken.keys.filter { it.first != scope }
        return { lists = lists.map { (key, messages) -> key to messages.restoring(taken[key]) } }
    }

    fun clear() {
        lists = emptyList()
    }

    /** Applies a change made on the device to every kept list, so none shows it undone. */
    internal fun edit(change: (List<MailMessage>) -> List<MailMessage>) {
        lists = lists.map { (key, messages) -> key to change(messages) }
    }
}

private fun List<MailMessage>.restoring(row: IndexedValue<MailMessage>?): List<MailMessage> =
    if (row == null || any { it.id == row.value.id }) this else take(row.index) + row.value + drop(row.index)
