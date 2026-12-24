package com.otusfoss.mail.feature.read.presentation

/**
 * These mailboxes by Email id, with each email of [listed] they lack, except those [gone]. Both are
 * newest first, so such an email goes after the one [listed] has before it.
 */
internal fun Map<String, Set<String>>.withListed(
    listed: Map<String, Set<String>>,
    gone: Set<String>,
): Map<String, Set<String>> {
    val following = mutableMapOf<String?, MutableList<String>>()
    var previous: String? = null
    listed.keys.forEach { id ->
        if (id in this) {
            previous = id
        } else if (id !in gone) {
            following.getOrPut(previous) { mutableListOf() } += id
        }
    }
    return buildMap {
        fun putFollowing(id: String?) = following[id]?.forEach { put(it, listed.getValue(it)) }
        putFollowing(null)
        this@withListed.forEach { (id, mailboxIds) ->
            put(id, mailboxIds)
            putFollowing(id)
        }
    }
}
