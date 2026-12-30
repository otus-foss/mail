package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.core.messages.domain.listedAt
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

/**
 * The upcoming rows, the soonest first, then the rows on top for a reply, the newest reply first,
 * then the others by [order], by default as they arrived. On one day a date without a time stands
 * before every time. Equal rows stand as they arrived too, wherever a page or an undone delete puts
 * them.
 */
internal fun List<MailMessage>.upcomingFirst(order: Comparator<MailMessage> = newestFirst): List<MailMessage> {
    val (replied, others) = partition { it.placedBy?.reply != null }
    val (upcoming, listed) = others.partition { it.placedBy?.upcoming == true }
    return upcoming.sortedWith(soonestFirst) + replied.sortedWith(newestReplyFirst) + listed.sortedWith(order)
}

/** The place on top of a row that is there for this date, [dated] or [shows] as in [RowPlacement]. */
internal fun MailDate.placement(
    dated: Boolean = false,
    shows: MailDate? = null,
): RowPlacement = RowPlacement(day.atTime(time ?: MIDNIGHT), upcoming = true, dated, shows, wholeDay = time == null)

internal val newestFirst = compareByDescending<MailMessage> { it.listedAt }

private val soonestFirst =
    compareBy<MailMessage>({ it.placedBy?.at }, { it.placedBy?.wholeDay != true }).thenByDescending { it.lastReceived }

private val newestReplyFirst =
    compareByDescending<MailMessage> { it.placedBy?.reply?.arrived }.thenByDescending { it.lastReceived }

private val MIDNIGHT = LocalTime(0, 0)
