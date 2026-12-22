package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * The day, and the time when it is sure, that a booking shows. An [instant] was read as a moment
 * and shown on the device's clock.
 */
internal data class Reading(
    val day: LocalDate,
    val time: LocalTime? = null,
    val offset: UtcOffset? = null,
    val instant: Boolean = false,
)

/**
 * Reads a booking's times against what the mail's [texts] print. Many shops write a local time and
 * mark it as UTC, so a time with `Z` or a zero offset may be the clock as written or the instant on
 * the device's clock in [zone], and only the text beside its day tells which.
 */
internal class BookingClock(
    texts: List<String>,
    private val zone: TimeZone,
) {
    private val printed = PrintedText(texts)

    /**
     * Null when not even the day is sure. [other] is the stamp at the item's other end, whose clock
     * says nothing against this one. An [overnight] stay has no midnight: it stands for the day.
     */
    fun read(
        stamp: Stamp,
        other: Stamp? = null,
        overnight: Boolean = false,
    ): Reading? {
        val time = stamp.time ?: return Reading(stamp.day)
        val written = Reading(stamp.day, time, stamp.offset.takeUnless { stamp.zulu })
        return when {
            time == MIDNIGHT -> written.takeIf { !overnight && printed.midnight(stamp.day) } ?: Reading(stamp.day)
            stamp.offset == UtcOffset.ZERO -> readUtc(written, time, other)
            else -> written
        }
    }

    private fun readUtc(
        written: Reading,
        time: LocalTime,
        other: Stamp?,
    ): Reading? {
        val instant = LocalDateTime(written.day, time).toInstant(UtcOffset.ZERO)
        val local = instant.toLocalDateTime(zone)
        val asWritten = written.takeIf { printed.onlyClock(written.day, time, other?.time) }
        if (local.date == written.day && local.time == time) return asWritten ?: dayAlone(written.day)
        val device = Reading(local.date, local.time, zone.offsetAt(instant), instant = true)
        val onDevice = device.takeIf { printed.onlyClock(local.date, local.time, other?.deviceTime()) }
        return listOfNotNull(asWritten, onDevice).singleOrNull() ?: dayAlone(written.day)
    }

    /** The one day the text prints among those an instant written on [day] can fall on somewhere. */
    private fun dayAlone(day: LocalDate): Reading? =
        (-1..1)
            .map { day.plus(it, DateTimeUnit.DAY) }
            .filter(printed::prints)
            .singleOrNull()
            ?.let { Reading(it) }

    private fun Stamp.deviceTime(): LocalTime? =
        time?.let { LocalDateTime(day, it).toInstant(offset ?: UtcOffset.ZERO).toLocalDateTime(zone).time }
}
