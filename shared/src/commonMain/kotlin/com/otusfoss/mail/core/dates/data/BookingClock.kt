package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** The day, and the time when it is sure, that a booking shows. */
internal data class Reading(
    val day: LocalDate,
    val time: LocalTime? = null,
    val offset: UtcOffset? = null,
)

/**
 * Reads a booking's times against what the mail prints. Many shops write a local time and mark it
 * as UTC, so a time with `Z` or a zero offset counts as written only when the mail prints that
 * clock, and as an instant, on the device's clock in [zone], only when it prints that one.
 */
internal class BookingClock(
    texts: List<String>,
    private val zone: TimeZone,
) {
    private val printed by lazy { printedTimes(texts) }

    /** Null when not even the day is sure. */
    fun read(stamp: Stamp): Reading? {
        val time = stamp.time ?: return Reading(stamp.day)
        val written = Reading(stamp.day, time, stamp.offset.takeUnless { stamp.zulu })
        return when {
            stamp.offset == UtcOffset.ZERO -> readUtc(written, time)

            // Midnight that the mail never prints stands for the day alone.
            time == MIDNIGHT && MIDNIGHT !in printed -> Reading(stamp.day)

            else -> written
        }
    }

    private fun readUtc(
        written: Reading,
        time: LocalTime,
    ): Reading? {
        val instant = LocalDateTime(written.day, time).toInstant(UtcOffset.ZERO)
        val local = instant.toLocalDateTime(zone)
        val asWritten = time in printed
        val onDevice = local.time in printed
        val sameClock = local.date == written.day && local.time == time
        return when {
            asWritten && (sameClock || !onDevice) -> written
            onDevice && !asWritten -> Reading(local.date, local.time, zone.offsetAt(instant))
            time == MIDNIGHT || local.date == written.day -> Reading(written.day)
            else -> null
        }
    }
}
