package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.isFromFileAlone
import com.otusfoss.mail.core.relay.data.crypto.sha256
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * The uids a date's event can go by, the same on every device and at every try, so saving twice
 * makes one event. A date of a calendar file has the file's, [ofFile], which the invite card saves
 * under. A booking is one event whichever of its sender's mails names it; any other date belongs to
 * its mail. [ofDay] names this date's event and no other's. [ofBooking] is the booking's number
 * alone, for a mail that gives the booking one date; a date of no booking has none. A date of booking
 * data with a file has all three, since an earlier mail about the booking may have had no file.
 */
internal data class DateUids(
    val ofDay: String,
    val ofBooking: String?,
    val ofFile: String? = null,
)

internal fun CalendarDate.uids(accountId: String): DateUids {
    val file = date.uid ?: return hashedUids(accountId)
    return if (date.isFromFileAlone) {
        DateUids(
            ofDay = file,
            ofBooking = null,
        )
    } else {
        hashedUids(accountId).copy(ofFile = file)
    }
}

/** Everyone the calendar is shared with can read a uid, so it is a hash. */
private fun CalendarDate.hashedUids(accountId: String): DateUids {
    val booking = date.booking
    val day = (date.found ?: date.day).toString()
    if (booking == null || sender == null) {
        return DateUids(uidOf("mail", accountId, mail.emailId, date.kind.name, date.title.orEmpty(), day), null)
    }
    return DateUids(
        ofDay = uidOf("booking", accountId, sender, booking, day),
        ofBooking = uidOf("booking", accountId, sender, booking),
    )
}

/**
 * The file's uid, else the booking's. A booking number given two dates does not tell them apart, so
 * the new event's uid then has its day.
 */
internal fun CalendarDate.newUid(accountId: String): String =
    uids(accountId).run { ofFile ?: ofBooking?.takeUnless { sharesBooking } ?: ofDay }

/**
 * The event of this date among those [held] under its uids. The uid this device saved is it, then
 * the file's. Then one that starts at [span], as the date does, then the one of its day, wherever it
 * was moved to.
 * The booking's own uid stands for it last, and never when the booking has other dates, whose
 * event that one may be.
 */
internal fun CalendarDate.eventIn(
    held: List<CalendarEvent>,
    uids: DateUids,
    span: DateSpan,
): CalendarEvent? {
    val named = held.filter { it.recurrenceId == null }.associateBy { it.uid.orEmpty() }
    val ofDay = named[uids.ofDay]
    val ofBooking = uids.ofBooking?.let(named::get)
    return uid?.let(named::get)
        ?: uids.ofFile?.let(named::get)
        ?: listOfNotNull(ofDay, ofBooking).firstOrNull { it.startsAs(span) }
        ?: ofDay
        ?: ofBooking.takeUnless { sharesBooking }
}

/** As JSON, so that no two lists of names read the same. */
private fun uidOf(vararg names: String): String =
    sha256(JsonArray(names.map(::JsonPrimitive)).toString().encodeToByteArray()).toHexString()
