package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.isSameDateAs
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/** The event that this device knows holds [date] of [mail]; null when it knows of none. */
fun MailDates.event(
    mail: MessageKey,
    date: MailDate,
): SavedDate? = decisions[mail]?.events?.firstOrNull { it.date.isSameDateAs(date) }

/**
 * What records that the calendar holds a date of [mail] as the event of a uid, or with no uid that
 * it holds none. It does nothing once the login was forgotten, however late it is called.
 */
fun MailDates.eventRecorder(mail: MessageKey): (date: MailDate, uid: String?) -> Unit {
    val removal = removals[mail.loginId]
    return { date, uid -> if (removals[mail.loginId] == removal) recordEvent(mail, date, uid) }
}

/** [dated] as the calendar is asked about it. */
internal fun MailDates.calendarDate(dated: DatedMail): CalendarDate {
    val record = shown.records[dated.mail]
    val booking = dated.date.booking
    val sameBooking =
        record
            ?.found
            ?.dates
            .orEmpty()
            .count { it.booking == booking }
    return CalendarDate(
        dated.mail,
        dated.date,
        record?.sender,
        uid = event(dated.mail, dated.date)?.uid,
        sharesBooking = booking != null && sameBooking > 1,
    )
}

private fun MailDates.recordEvent(
    mail: MessageKey,
    date: MailDate,
    uid: String?,
) {
    val before = current[mail]
    val saved = before?.events.orEmpty()
    val others = saved.filterNot { it.date.isSameDateAs(date) }
    val events = if (uid == null) others else others + SavedDate(uid, date)
    if (events == saved) return
    val until = lastDay(mail, listOf(date)) ?: return
    write(mail, before?.copy(events = events, until = until) ?: DateDecision(null, until, events = events))
}
