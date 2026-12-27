package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.isNamedWith
import com.otusfoss.mail.core.dates.domain.isSameDateAs
import com.otusfoss.mail.core.dates.domain.namedDay
import com.otusfoss.mail.core.dates.domain.namedTime
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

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
    // Also while the switch is off, so that what the card added is known to be the app's later.
    shown.counted[mail].orEmpty().forEach { date ->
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
            asRead.copy(
                day = file.day,
                time = file.time,
                offset = file.offset,
                found = asRead.namedDay.takeIf { it != file.day },
                foundTime = asRead.namedTime.takeIf { it != file.time },
            )
        } ?: asRead
    val apart = date.day != asRead.day || date.time != asRead.time
    return SavedDate(uid, added, zone, written = true, apart = apart)
}

/** [dated] as the calendar is asked about it. */
internal fun MailDates.calendarDate(dated: DatedMail): CalendarDate {
    val (mail, date) = dated
    val sender = shown.records[mail]?.sender
    val saved = event(mail, date)
    val namings = namings(dated, sender)
    val shared = date.booking != null && namings.any { it.size > 1 }
    // A reminder has no file, and its event may be the one of the confirmation's file.
    val filed = date.copy(uid = date.uid ?: fileUid(dated, namings, shared) ?: saved?.date?.uid)
    val wrote = written(mail.loginId, sender, filed.uid)
    return CalendarDate(
        mail,
        filed,
        sender,
        uid = saved?.uid ?: bookedUid(dated, sender),
        sharesBooking = shared,
        session = date.namedTime.takeIf { namings.any { it.hasTwoOn(date.namedDay) } },
        zone = saved?.zone,
        written = wrote.isNotEmpty(),
        writtenAs = wrote.eventIds(),
    )
}

/**
 * The uid of the calendar file that came with one of these [namings] of the booking of [dated], if
 * any one this device added. A booking [shared] by several dates has a file for each.
 */
private fun MailDates.fileUid(
    dated: DatedMail,
    namings: List<List<MailDate>>,
    shared: Boolean,
): String? {
    if (dated.date.booking == null) return null
    val uids = namings.flatten().filter { !shared || it.isNamedWith(dated.date) }.mapNotNull { it.uid }
    val sender = shown.records[dated.mail]?.sender
    return uids.firstOrNull { added(dated.mail.loginId, sender, it) } ?: uids.firstOrNull()
}

/**
 * The uid this device added the booking of [dated] under, at the same time, from another mail of
 * [sender]. That mail's file may have had a uid of its own.
 */
private fun MailDates.bookedUid(
    dated: DatedMail,
    sender: String?,
): String? {
    val (mail, date) = dated
    if (date.booking == null || sender == null) return null
    return written(mail.loginId, sender)
        .firstOrNull { it.date.booking == date.booking && it.date.isNamedWith(date) }
        ?.uid
}

/**
 * What each mail that can name the event of [dated] gives under its name. For a booking that is every
 * mail of this login and [sender] about it: when a confirmation gives it two dates, as of a trip there
 * and back, a reminder of one of them shares it too. Any other date is its own mail's alone.
 */
private fun MailDates.namings(
    dated: DatedMail,
    sender: String?,
): List<List<MailDate>> {
    val (own, date) = dated
    val booking = date.booking
    if (booking == null || sender == null) {
        val dates =
            shown.records[own]
                ?.found
                ?.dates
                .orEmpty()
        return listOf(dates.filter { it.kind == date.kind && it.booking == booking && it.title == date.title })
    }
    return shown.records
        .filter { (mail, record) -> mail.loginId == own.loginId && record.sender == sender }
        .map { (_, record) -> record.found.dates.filter { it.booking == booking } }
}

/** Whether two of these are on [day], at different times or one at none. */
private fun List<MailDate>.hasTwoOn(day: LocalDate): Boolean =
    filter { it.namedDay == day }.distinctBy { it.namedTime }.size > 1

/**
 * [entry] as it is kept for [date] of [mail]. Finding an event again says nothing of who added it, so
 * that comes from what was recorded before, as does the uid of a file that only another mail has.
 */
private fun MailDates.found(
    mail: MessageKey,
    date: MailDate,
    entry: SavedDate,
): SavedDate {
    val wrote = written(mail.loginId, shown.records[mail]?.sender, entry.uid)
    return entry.copy(
        date = entry.date.copy(uid = calendarDate(DatedMail(mail, date)).date.uid),
        written = entry.written || wrote.isNotEmpty(),
        eventId = entry.eventId ?: wrote.takeUnless { entry.written }?.firstNotNullOfOrNull { it.eventId },
    )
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
    val kept = entry?.let { found(mail, date, it) }
    val events = others.take(at) + listOfNotNull(kept) + others.drop(at)
    if (events == saved) return
    val until = lastDay(mail, listOf(date), before) ?: return
    val next = before?.copy(events = events, until = until) ?: DateDecision(null, until, events = events)
    write(mapOf(mail to next))
}
