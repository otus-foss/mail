package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.mail.putObject
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Saves these [records] of [loginId], each for as long as it can matter. */
internal suspend fun MailCache.keep(
    loginId: String,
    records: Map<String, DateRecord>,
) {
    if (records.isEmpty()) return
    val zone = TimeZone.currentSystemDefault()
    write(loginId) {
        records.forEach { (id, record) ->
            putObject(CacheKind.Dates, id, DateRecord.serializer(), record, record.keptFrom(zone))
        }
    }
}

/**
 * The time [MailCache.trim] goes by for this record. A record that only tells of a code goes by its
 * arrival. Any other speaks for the conversation's older mail, whose dates can be as far ahead as
 * the finder looks, and a later mail can move a booking that long. So it stays until then, or until
 * its own last date is over. If it went first, a replaced or removed date would show again. One whose
 * calendar file the server has not answered for yet can still turn out to be such a record.
 */
private fun DateRecord.keptFrom(zone: TimeZone): Long {
    val speaks = found.dates.isNotEmpty() || found.calledOff.isNotEmpty() || found.withdrawals.isNotEmpty()
    if (!speaks && !awaitsFile) return arrived
    val asFarAsDatesGo =
        Instant
            .fromEpochMilliseconds(arrived)
            .toLocalDateTime(zone)
            .date
            .plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    return (found.dates.map { it.day } + asFarAsDatesGo)
        .max()
        .plus(1, DateTimeUnit.DAY)
        .atStartOfDayIn(zone)
        .toEpochMilliseconds()
}
