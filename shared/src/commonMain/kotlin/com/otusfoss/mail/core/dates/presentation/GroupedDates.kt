package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.datesThatCount
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/** The [records] and [decisions] held at one time, with the dates that count among them, grouped once. */
internal class GroupedDates(
    val records: Map<MessageKey, DateRecord>,
    val decisions: Map<MessageKey, DateDecision>,
) {
    val counted: Map<MessageKey, List<MailDate>> = datesThatCount(records, decisions)

    fun with(read: ReadRecords): GroupedDates = GroupedDates(records - read.empty + read.found, decisions)
}

/** [read] added to the dates held [before], which gives [after]. */
internal class Addition(
    val read: ReadRecords,
    val before: GroupedDates,
    val after: GroupedDates,
)

/**
 * What adding [read] makes of the dates held now. It only reads, so a caller can run it off the
 * main thread, which grouping thousands of records would hold up.
 */
internal fun MailDates.prepare(read: ReadRecords): Addition = shown.let { Addition(read, it, it.with(read)) }

/** Takes in what [prepare] made ahead, grouping again only if the dates changed meanwhile. */
internal fun MailDates.add(addition: Addition) {
    shown = if (addition.before === shown) addition.after else shown.with(addition.read)
}
