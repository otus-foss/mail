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
        lists = (listOf(key to messages) + lists.filterNot { it.first == key }).take(size)
    }

    /** Takes the row [id] off every kept list of [scope], which it left. */
    internal fun remove(
        scope: MailScope,
        id: String,
    ) {
        lists = lists.map { (key, messages) -> key to messages.filterNot { key.first == scope && it.id == id } }
    }

    fun clear() {
        lists = emptyList()
    }

    /** Applies a change made on the device to every kept list, so none shows it undone. */
    internal fun edit(change: (List<MailMessage>) -> List<MailMessage>) {
        lists = lists.map { (key, messages) -> key to change(messages) }
    }
}
