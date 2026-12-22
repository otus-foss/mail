package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.core.messages.domain.listedAt

/**
 * The upcoming rows, the soonest first, then the others by [order], by default as they arrived. On
 * one day a date without a time stands before every time. Equal rows stand as they arrived too,
 * wherever a page or an undone delete puts them.
 */
internal fun List<MailMessage>.upcomingFirst(order: Comparator<MailMessage> = newestFirst): List<MailMessage> {
    val (upcoming, listed) = partition { it.placedBy?.upcoming == true }
    return upcoming.sortedWith(soonestFirst) + listed.sortedWith(order)
}

internal val newestFirst = compareByDescending<MailMessage> { it.listedAt }

private val soonestFirst =
    compareBy<MailMessage>({ it.placedBy?.at }, { it.placedBy?.shows?.time }).thenByDescending { it.lastReceived }
