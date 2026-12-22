package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.listedAt

/**
 * The upcoming rows, the soonest first, then the others by [order], by default as they arrived. Two
 * rows of one minute stand as they arrived too, whichever a page holds.
 */
internal fun List<MailMessage>.upcomingFirst(order: Comparator<MailMessage> = newestFirst): List<MailMessage> {
    val (upcoming, listed) = partition { it.placedBy?.upcoming == true }
    return upcoming.sortedWith(soonestFirst) + listed.sortedWith(order)
}

internal val newestFirst = compareByDescending<MailMessage> { it.listedAt }

private val soonestFirst = compareBy<MailMessage> { it.placedBy?.at }.then(newestFirst)
