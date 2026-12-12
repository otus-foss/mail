package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.parseMessageDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Delivery dates and local clock times as printed by the sender. */
data class ArrivalEstimate(
    val day: LocalDate,
    val lastDay: LocalDate? = null,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
)

internal fun Parcel.estimate(texts: List<String>): ArrivalEstimate? {
    val structured = structuredEstimate()
    val written =
        texts.flatMap { text ->
            val source = text.take(ESTIMATE_LIMIT)
            DELIVERY.findAll(source).take(MAX_LABELS).mapNotNull { label ->
                val offset = label.range.last + 1
                writtenEstimate(source.substring(offset, minOf(offset + DATE_CONTEXT, source.length)))
            }
        }
    val estimates = (written + listOfNotNull(structured)).distinct()
    val date = estimates.map { it.day }.distinct().singleOrNull() ?: return null
    val details = estimates.filter { it.start != null || it.lastDay != null }.singleOrNull()
    return details ?: ArrivalEstimate(date)
}

private fun Parcel.structuredEstimate(): ArrivalEstimate? {
    val first = arrivalFrom?.let(::endpoint)
    val last = arrivalUntil?.let(::endpoint)
    val day = first?.day ?: last?.day ?: return null
    return if (first != null && last != null && first.day != last.day) {
        ArrivalEstimate(day, last.day).takeIf { first.day < last.day }
    } else {
        window(day, first?.time, last?.time)
    }
}

private class Endpoint(
    val day: LocalDate,
    val time: LocalTime?,
)

private fun endpoint(value: String): Endpoint? {
    val match = ISO.matchEntire(value.trim()) ?: return null
    return parseMessageDate(match.groupValues[1])?.let { Endpoint(it, match.groups[2]?.value?.let(::clock)) }
}

private fun writtenEstimate(text: String): ArrivalEstimate? {
    val match = DATE.find(text) ?: return null
    val range = TIME_RANGE.find(text.substring(match.range.last + 1))
    return parseMessageDate(match.groupValues[1])?.let { day ->
        window(day, range?.groupValues?.get(1)?.let(::clock), range?.groupValues?.get(2)?.let(::clock))
    }
}

private fun window(
    day: LocalDate,
    start: LocalTime?,
    end: LocalTime?,
): ArrivalEstimate =
    if (start != null && end != null && start < end) {
        ArrivalEstimate(day, start = start, end = end)
    } else {
        ArrivalEstimate(day)
    }

private fun clock(value: String): LocalTime? {
    val match = CLOCK.matchEntire(value) ?: return null
    val (hour, minute, period) = match.destructured
    val raw = hour.toInt()
    val h =
        when {
            period.isEmpty() -> raw
            raw !in 1..HALF_DAY -> null
            period.equals("pm", ignoreCase = true) -> raw % HALF_DAY + HALF_DAY
            else -> raw % HALF_DAY
        }
    return h?.let { runCatching { LocalTime(it, minute.toInt()) }.getOrNull() }
}

private const val HALF_DAY = 12
private const val ESTIMATE_LIMIT = 32_000
private const val MAX_LABELS = 8
private const val DATE_CONTEXT = 140
private val DELIVERY =
    Regex(
        """(?i)\b(?:zustelltag|zustelldatum|lieferdatum|liefertermin|voraussichtliche (?:zustellung|lieferung)|""" +
            """(?:expected|estimated|scheduled) (?:delivery|arrival)(?: date)?|delivery date|arriving|arrives|""" +
            """livraison prévue|date de livraison|consegna prevista)\b|预计送达""",
    )
private val DATE =
    Regex(
        """(?i)^[\s:：,-]*(?:(?:on|by|am|le|il)\s+)?(?:[\p{L}]{2,12}\.?,?\s+)?""" +
            """(\d{4}-\d\d-\d\d|\d{1,2}[./]\d{1,2}[./]\d{4}|""" +
            """(?:\d{1,2}\.?\s+[\p{L}]{3,12}|[\p{L}]{3,12}\s+\d{1,2}),?\s+\d{4})(?!\d)""",
    )
private val ISO = Regex("""(\d{4}-\d\d-\d\d)(?:T(\d\d:\d\d)(?::\d\d(?:\.\d+)?)?(?:Z|[+-]\d\d:\d\d)?)?""")
private const val TIME = """(\d{1,2}:\d{2}(?:\s?[ap]m)?)"""
private val CLOCK = Regex("""(?i)(\d{1,2}):(\d{2})\s?([ap]m)?""")
private val TIME_RANGE =
    Regex(
        """(?i)^[\s,·:.-]*(?:(?:between|from|zwischen|von|zeitfenster|delivery window|entre|dalle)[:\s]+)?""" +
            TIME + """\s*(?:uhr\s*)?(?:[-–—]|and|to|bis|und|et|alle)\s*""" + TIME + """(?!\d)""",
    )
