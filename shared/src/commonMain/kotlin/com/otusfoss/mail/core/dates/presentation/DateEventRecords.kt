package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.isSameDateAs
import com.otusfoss.mail.core.dates.domain.namedDay
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/** The event that this device knows holds [date] of [mail]; null when it knows of none. */
fun MailDates.event(
    mail: MessageKey,
    date: MailDate,
): SavedDate? = decisions[mail]?.events?.firstOrNull { it.date.isSameDateAs(date) }

/**
 * What records which event holds a date of [mail], or with none that no event does. It does nothing
 * once the login was forgotten, however late it is called.
 */
fun MailDates.eventRecorder(mail: MessageKey): (date: MailDate, event: SavedDate?) -> Unit {
    val removal = removals[mail.loginId]
    return { date, event ->
        if (removals[mail.loginId] == removal) recordEvent(mail, date, event)
    }
}

/**
 * Records that the invite card of [mail] added its file's event, in the time [zone] the file gives
 * it, or took it out, so that the mail's date from that file says so without asking the server.
 */
fun MailDates.cardStored(
    mail: MessageKey,
    stored: Boolean,
    zone: String? = null,
) {
    val record = eventRecorder(mail)
    val read = shown.records[mail]
    get(mail).forEach { date ->
        val uid = date.uid ?: return@forEach
        record(date, read.cardEvent(date, uid, zone).takeIf { stored })
    }
}

/**
 * The event the card adds for [date]: at the file's day and time, also where the user changed the
 * date since it was read. The date is then apart from the event, and adding it moves the one event.
 */
private fun DateRecord?.cardEvent(
    date: MailDate,
    uid: String,
    zone: String?,
): SavedDate {
    val asRead = this?.found?.dates?.firstOrNull { it.isSameDateAs(date) } ?: date
    val filed =
        this
            ?.file
            ?.found
            ?.dates
            ?.firstOrNull()
    val added =
        filed?.let { file ->
            val named = asRead.namedDay.takeIf { it != file.day }
            asRead.copy(day = file.day, time = file.time, offset = file.offset, found = named)
        } ?: asRead
    val apart = date.day != asRead.day || date.time != asRead.time
    return SavedDate(uid, added, zone, written = true, apart = apart)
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
        written = added(dated.mail.loginId, dated.date.uid),
    )
}

/** Whether this device added the event of a file's [uid], from any mail of the login. */
private fun MailDates.added(
    loginId: String,
    uid: String?,
): Boolean =
    uid != null &&
        decisions.any { (mail, decision) ->
            mail.loginId == loginId && decision.events.any { it.written && it.uid == uid }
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
    // Finding an event again says nothing of who added it.
    val kept = entry?.let { new -> new.copy(written = new.written || saved.any { it.written && it.uid == new.uid }) }
    val events = others.take(at) + listOfNotNull(kept) + others.drop(at)
    if (events == saved) return
    val until = lastDay(mail, listOf(date)) ?: return
    val next = before?.copy(events = events, until = until) ?: DateDecision(null, until, events = events)
    write(mapOf(mail to next))
}
