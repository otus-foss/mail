package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.LocalTime

/**
 * The clock times the [texts] print, such as "20:00", "20.00", "8:00 PM", "8pm", "20h00", or
 * "20 Uhr". A number with a point that reads as a price or a date is none.
 */
internal fun printedTimes(texts: List<String>): Set<LocalTime> =
    texts
        .asSequence()
        .flatMap { text -> CLOCK.findAll(text).mapNotNull { clockTime(text, it) } }
        .toSet()

private fun clockTime(
    text: String,
    match: MatchResult,
): LocalTime? {
    val (hour, after, mark) = match.destructured
    if (mark.isEmpty() && !standsAlone(text, match.range, after)) return null
    val half = mark.firstOrNull()?.lowercaseChar()?.takeIf { it == 'a' || it == 'p' }
    val minutes = after.drop(1).toIntOrNull() ?: 0
    return hourOfDay(hour.toInt(), half)
        ?.takeIf { minutes < MINUTES_AN_HOUR }
        ?.let { LocalTime(it, minutes) }
}

/** Whether a number without "am", "pm", or "Uhr" is a time: one with minutes that is no amount or date. */
private fun standsAlone(
    text: String,
    range: IntRange,
    after: String,
): Boolean =
    when {
        after.isEmpty() -> false
        after.startsWith('.') -> !priceOrDate(text, range, after.drop(1))
        else -> true
    }

/** The hour from 0 to 23, reading [half] as `a` or `p` of a 12-hour clock. */
private fun hourOfDay(
    hour: Int,
    half: Char?,
): Int? =
    when {
        half == null -> hour.takeIf { it < HOURS_A_DAY }
        hour !in 1..HALF_DAY -> null
        else -> hour % HALF_DAY + if (half == 'p') HALF_DAY else 0
    }

/** Whether "20.00" at [range] is an amount such as "CHF 20.00", or starts a date such as "20.03.2027". */
private fun priceOrDate(
    text: String,
    range: IntRange,
    minute: String,
): Boolean {
    val before = text.substring(maxOf(0, range.first - MONEY_REACH), range.first)
    val after = text.substring(range.last + 1, minOf(text.length, range.last + 1 + MONEY_REACH))
    // "20.03." is the twentieth of March; "20.00." only ends a sentence.
    val dayAndMonth = after.startsWith('.') && minute.toInt() in 1..MONTHS
    return dayAndMonth || MONEY_BEFORE.containsMatchIn(before) || MONEY_OR_MORE_DIGITS.containsMatchIn(after)
}

private val CLOCK =
    Regex(
        """(?<![\d:.,'’])(\d{1,2})([:.h]\d{2})?(?!\d)""" +
            """(?:[\s\u00A0\u202F]{0,2}([ap]\.?m\.?(?!\p{L})|uhr(?!\p{L})))?""",
        RegexOption.IGNORE_CASE,
    )
private val MONEY_BEFORE = Regex("""(?:CHF|EUR|USD|GBP|Fr\.|[€$£])[\s\u00A0\u202F]{0,2}$""", RegexOption.IGNORE_CASE)
private val MONEY_OR_MORE_DIGITS =
    Regex("""^(?:[.,]\d|[\s\u00A0\u202F]{0,2}(?:CHF|EUR|USD|GBP|[€$£%]))""", RegexOption.IGNORE_CASE)
private const val MONEY_REACH = 6
private const val MONTHS = 12
private const val HOURS_A_DAY = 24
private const val HALF_DAY = 12
private const val MINUTES_AN_HOUR = 60
