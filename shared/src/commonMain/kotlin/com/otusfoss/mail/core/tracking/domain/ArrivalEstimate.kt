package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MESSAGE_MONTH_NAMES
import kotlinx.datetime.LocalTime

/** Delivery dates and local clock times as printed by the sender. */
data class ArrivalEstimate(
    val day: ArrivalDay,
    val lastDay: ArrivalDay? = null,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
)

internal fun List<Parcel>.estimate(texts: List<String>): ArrivalEstimate? {
    val structured = mapNotNull { it.structuredEstimate() }
    val written =
        texts.flatMap { text ->
            val source = text.take(ESTIMATE_LIMIT)
            DELIVERY.findAll(source).take(MAX_LABELS).mapNotNull { label ->
                val offset = label.range.last + 1
                writtenEstimate(source.substring(offset, minOf(offset + DATE_CONTEXT, source.length)))
            }
        }
    val estimates = written + structured
    val day = estimates.map { it.day }.agreedDay() ?: return null
    val lastDays = estimates.mapNotNull { it.lastDay }
    val windows = estimates.filter { it.start != null }.map { it.copy(day = day) }.distinct()
    return when {
        lastDays.isEmpty() -> windows.singleOrNull() ?: ArrivalEstimate(day)
        windows.isNotEmpty() -> null
        else -> deliveryRange(day, lastDays.agreedDay())
    }
}

private fun Parcel.structuredEstimate(): ArrivalEstimate? {
    val first = arrivalFrom?.let(::endpoint)
    val last = arrivalUntil?.let(::endpoint)
    val day = first?.day ?: last?.day ?: return null
    return if (first != null && last != null && first.day != last.day) {
        deliveryRange(day, last.day)
    } else {
        window(day, first?.time, last?.time)
    }
}

private class Endpoint(
    val day: ArrivalDay,
    val time: LocalTime?,
)

private fun endpoint(value: String): Endpoint? {
    val match = ISO.matchEntire(value.trim()) ?: return null
    return parseArrivalDay(match.groupValues[1])?.let { Endpoint(it, match.groups[2]?.value?.let(::clock)) }
}

private fun writtenEstimate(text: String): ArrivalEstimate? {
    val match = DATE.find(text) ?: return sharedMonthRange(text)
    val rest = text.substring(match.range.last + 1)
    val times = TIME_RANGE.find(rest)
    val separator = DATE_SEPARATOR.find(rest)
    val last = separator?.let { firstDate(rest.substring(it.range.last + 1)) }
    return parseArrivalDay(match.groupValues[1])?.let { day ->
        when {
            times != null -> window(day, clock(times.groupValues[1]), clock(times.groupValues[2]))
            last != null -> deliveryRange(day, last)
            separator != null -> sharedMonthRange(text)
            else -> ArrivalEstimate(day)
        }
    }
}

/** Expand "10–12 Dec 2026" into two complete dates without assuming a month or year. */
private fun sharedMonthRange(text: String): ArrivalEstimate? {
    val days = DAYS.find(text) ?: return null
    val start = firstDate(text.replaceRange(days.range, days.groupValues[1]))
    val end = firstDate(text.replaceRange(days.range, days.groupValues[2]))
    return start?.let { deliveryRange(it, end) }
}

private fun firstDate(text: String): ArrivalDay? =
    DATE
        .find(text)
        ?.groupValues
        ?.get(1)
        ?.let(::parseArrivalDay)

private fun deliveryRange(
    first: ArrivalDay,
    last: ArrivalDay?,
): ArrivalEstimate? = last?.takeIf(first::precedes)?.let { ArrivalEstimate(first, it) }

private fun window(
    day: ArrivalDay,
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
        """\b(?:zustelltag|zustelldatum|lieferdatum|liefertermin|voraussichtliche (?:zustellung|lieferung)|""" +
            """(?:expected|estimated|scheduled) (?:delivery|arrival)(?: date)?|delivery date|arriving|arrives|""" +
            """livraison prévue|date de livraison|consegna prevista|data di consegna|""" +
            """bezorgdatum|verwachte bezorging|entrega prevista|fecha de entrega(?: prevista)?|""" +
            """(?:przewidywana )?data dostawy|planowana dostawa)\b|预计(?:送达|到达)(?:时间)?""",
        RegexOption.IGNORE_CASE,
    )
private val MONTH = """(?:$MESSAGE_MONTH_NAMES)\b\.?"""
private val NAMED_DAY = """(?:\d{1,2}\.?\s+(?:de )?$MONTH|$MONTH\s+\d{1,2})(?:,?\s+(?:de )?\d{4})?"""
private val DATE =
    Regex(
        """(?i)^[\s:：,-]*(?:(?:on|by|am|le|il|el|op|between|zwischen|vom|entre)\s+)?(?:\p{L}{2,12}\.?,?\s+)?""" +
            """(\d{4}-\d\d-\d\d|\d{1,2}[./]\d{1,2}[./]\d{4}|\d{1,2}\.\d{1,2}\.|""" +
            """(?:\d{4}年)?\d{1,2}月\d{1,2}日|$NAMED_DAY)(?!\d)""",
    )
private const val SEPARATOR = """(?:[-–—]|bis|through|to|au|al|至|und|and|et)"""
private val DAYS = Regex("""(?i)(?<![\d:])(\d{1,2})\.?\s*$SEPARATOR\s*(\d{1,2})(?![\d:])""")
private val DATE_SEPARATOR = Regex("""(?i)^\s*$SEPARATOR\s*(?=(?:\p{L}{2,12}[.,]?\s+){0,2}\d)""")
private val ISO = Regex("""(\d{4}-\d\d-\d\d)(?:T(\d\d:\d\d)(?::\d\d(?:\.\d+)?)?(?:Z|[+-]\d\d:\d\d)?)?""")
private const val TIME = """(\d{1,2}:\d{2}(?:\s?[ap]m)?)"""
private val CLOCK = Regex("""(?i)(\d{1,2}):(\d{2})\s?([ap]m)?""")
private val TIME_RANGE =
    Regex(
        """(?i)^[\s,·:.-]*""" +
            """(?:(?:between|from|zwischen|von|zeitfenster|delivery window|entre|dalle|tussen|od)[:\s]+)?""" +
            TIME + """\s*(?:uhr\s*)?(?:[-–—]|and|to|bis|und|et|alle|en|y|do|至)\s*""" + TIME + """(?!\d)""",
    )
