package com.otusfoss.mail.feature.outofoffice.data

import com.otusfoss.core.json.types.toUtcDateOrNull
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.core.mail.VacationResponseObject
import com.otusfoss.mail.core.messages.data.htmlToText
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * The reply with its days in [zone]. The server stops just before `toDate`, so the last day is the
 * one that holds the moment before it. A reply another app wrote only as HTML shows its text.
 */
internal fun VacationResponseObject.toReply(zone: TimeZone): OutOfOfficeReply =
    OutOfOfficeReply(
        enabled = isEnabled,
        firstDay = fromDate?.toUtcDateOrNull()?.dayIn(zone),
        lastDay = toDate?.toUtcDateOrNull()?.minus(1.milliseconds)?.dayIn(zone),
        message = textBody?.ifBlank { null } ?: htmlBody?.htmlToText().orEmpty(),
        startsAt = fromDate?.toUtcDateOrNull(),
        endsAt = toDate?.toUtcDateOrNull(),
    )

/**
 * The properties that differ from [saved], so an edit leaves the subject, and dates and text it
 * did not touch, as another app wrote them. A new message replaces an HTML body, which servers
 * would otherwise still send.
 */
internal fun OutOfOfficeReply.patch(
    saved: OutOfOfficeReply,
    zone: TimeZone,
): JsonObject =
    JsonObject(
        buildMap {
            if (enabled != saved.enabled) put("isEnabled", JsonPrimitive(enabled))
            if (firstDay != saved.firstDay) put("fromDate", firstDay.startIn(zone))
            if (lastDay != saved.lastDay) put("toDate", lastDay?.plus(1, DateTimeUnit.DAY).startIn(zone))
            if (message != saved.message) {
                put("textBody", JsonPrimitive(message))
                put("htmlBody", JsonNull)
            }
        },
    )

private fun Instant.dayIn(zone: TimeZone): LocalDate = toLocalDateTime(zone).date

private fun LocalDate?.startIn(zone: TimeZone): JsonElement =
    this?.let { JsonPrimitive(it.atStartOfDayIn(zone).toUtcDateSeconds()) } ?: JsonNull
