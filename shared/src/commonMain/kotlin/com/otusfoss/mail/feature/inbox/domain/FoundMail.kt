package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.threadKey

/** The conversations the server found for [search], by [threadKey]. */
data class FoundMail(
    val search: InboxSearch,
    val threads: Set<String>,
) {
    /**
     * Whether these still answer [typed]: the same search, or one with letters added or deleted at
     * its end. Until the server answers the new text, the earlier matches stay, so rows do not
     * leave and come back between two letters.
     */
    fun appliesTo(typed: InboxSearch): Boolean {
        val (before, now) = listOf(search, typed).map { it.terms.joinToString(" ") }
        return (now.startsWith(before) || before.startsWith(now)) &&
            typed.copy(query = "") == search.copy(query = "")
    }
}
