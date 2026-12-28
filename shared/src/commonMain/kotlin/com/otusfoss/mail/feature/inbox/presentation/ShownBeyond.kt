package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.domain.listedMoment

/**
 * This server answer, which has more to load, followed by the rows of [shown] past its last row
 * in [sort] order. The server has not reached those yet, so they stay until a later page confirms
 * or drops them, and a partial answer never hides a match the device already showed. A row within
 * the answer's range that the answer left out is no match, and goes. So does a row that was on top
 * for its date, which says nothing about how far the list reached.
 */
internal fun List<MailMessage>.withShownBeyond(
    shown: List<MailMessage>,
    sort: FilterSort,
): List<MailMessage> {
    val ids = map { it.id }.toSet()
    val boundary = lastOrNull()?.listedMoment ?: return this + shown.filterNot { it.id in ids || it.isDated }
    val beyond = { message: MailMessage ->
        if (sort == FilterSort.NewestFirst) message.listedMoment < boundary else message.listedMoment > boundary
    }
    return this + shown.filter { it.id !in ids && !it.isDated && beyond(it) }
}
