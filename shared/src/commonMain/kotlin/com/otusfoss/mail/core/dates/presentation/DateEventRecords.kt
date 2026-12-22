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
 * What records that the calendar holds a date of [mail] as the event of a uid in a time zone, or
 * with no uid that it holds none. It does nothing once the login was forgotten, however late it is
 * called.
 */
fun MailDates.eventRecorder(mail: MessageKey): (date: MailDate, uid: String?, zone: String?) -> Unit {
    val removal = removals[mail.loginId]
    return { date, uid, zone ->
        if (removals[mail.loginId] == removal) recordEvent(mail, date, uid?.let { SavedDate(it, date, zone) })
    }
}

/**
 * Records that the invite card of [mail] put its file's event in the calendar, or took it out, so
 * that the mail's date from that file says so without asking the server.
 */
fun MailDates.cardStored(
    mail: MessageKey,
    stored: Boolean,
) {
    val record = eventRecorder(mail)
    // The time zone is the file's own, which the next lookup of the event supplies.
    get(mail).filter { it.uid != null }.forEach { record(it, it.uid.takeIf { stored }, null) }
}

/** [dated] as the calendar is asked about it. */
internal fun MailDates.calendarDate(dated: DatedMail): CalendarDate {
    val sender = shown.records[dated.mail]?.sender
    val saved = event(dated.mail, dated.date)
    return CalendarDate(
        dated.mail,
        dated.date,
        sender,
        uid = saved?.uid,
        sharesBooking = sharesBooking(dated.mail.loginId, sender, dated.date.booking),
        zone = saved?.zone,
    )
}

/**
 * Whether a mail of this login and [sender] gives [booking] two dates, as a confirmation of a trip
 * there and back does. A reminder of one of them then shares it too.
 */
private fun MailDates.sharesBooking(
    loginId: String,
    sender: String?,
    booking: String?,
): Boolean =
    booking != null &&
        shown.records.any { (mail, record) ->
            mail.loginId == loginId &&
                record.sender == sender &&
                record.found.dates.count { it.booking == booking } > 1
        }

private fun MailDates.recordEvent(
    mail: MessageKey,
    date: MailDate,
    entry: SavedDate?,
) {
    val before = current[mail]
    val saved = before?.events.orEmpty()
    val others = saved.filterNot { it.date.isSameDateAs(date) }
    // Where it was, so that looking up a mail's dates in turn does not count as a change of them.
    val at = saved.takeWhile { !it.date.isSameDateAs(date) }.size
    val events = others.take(at) + listOfNotNull(entry) + others.drop(at)
    if (events == saved) return
    val until = lastDay(mail, listOf(date)) ?: return
    val next = before?.copy(events = events, until = until) ?: DateDecision(null, until, events = events)
    write(mapOf(mail to next))
}
