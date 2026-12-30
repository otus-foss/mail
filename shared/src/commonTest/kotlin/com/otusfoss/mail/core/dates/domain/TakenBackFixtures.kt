package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

internal const val RAIL = "tickets.example.ch"

/** A made-up train's ticket on [day] of March 2027 at [hour], under [booking]. */
internal fun leg(
    day: Int,
    hour: Int? = 8,
    booking: String? = "K1",
) = MailDate(
    DateKind.Event,
    LocalDate(2027, 3, day),
    hour?.let { LocalTime(it, 0) },
    booking = booking,
    source = DateSource.Booking,
)

internal fun off(
    day: Int? = null,
    booking: String = "K1",
) = CalledOff(booking, day?.let { LocalDate(2027, 3, it) })

/** A record of a mail that arrived at [arrived] with [dates] and [calls]. */
internal fun record(
    arrived: Long,
    vararg dates: MailDate,
    calls: List<CalledOff> = emptyList(),
    sender: String? = RAIL,
) = DateRecord(DATE_FINDER_VERSION, arrived, sender, FoundDates(dates.toList(), calls))

internal fun mailOf(
    id: String,
    login: String = "ada",
) = MessageKey(login, id)

/** The days that count for each of [records] by mail id, with no decisions. */
internal fun daysThatCount(vararg records: Pair<String, DateRecord>): Map<String, List<Int>> =
    datesThatCount(records.associate { (id, record) -> mailOf(id) to record }, emptyMap())
        .entries
        .associate { (key, dates) -> key.emailId to dates.map { it.day.day } }
