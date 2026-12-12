package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.parseMessageDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

/** Keep the year absent when a notice only names a day and month. */
data class ArrivalDay(
    val month: Month,
    val day: Int,
    val year: Int? = null,
) {
    internal constructor(date: LocalDate) : this(date.month, date.day, date.year)

    val date: LocalDate? get() = year?.let { LocalDate(it, month, day) }

    // The formatter needs a complete date. A leap year also lets it print 29 Feb.
    internal val monthDay: LocalDate get() = LocalDate(LEAP_YEAR, month, day)

    internal fun precedes(last: ArrivalDay): Boolean {
        val firstDate = date
        val lastDate = last.date
        if (firstDate != null && lastDate != null) return firstDate < lastDate
        return monthDay < last.monthDay || (month == Month.DECEMBER && last.month == Month.JANUARY)
    }
}

/** A matching full date in the same email can supply a year. Conflicting dates cannot. */
internal fun List<ArrivalDay>.agreedDay(): ArrivalDay? {
    val precise = firstOrNull { it.year != null } ?: firstOrNull() ?: return null
    return precise.takeIf { all { it == precise || (it.year == null && it.monthDay == precise.monthDay) } }
}

internal fun parseArrivalDay(text: String): ArrivalDay? {
    if (YEAR.containsMatchIn(text)) return parseMessageDate(text)?.let(::ArrivalDay)
    val forValidation =
        when {
            '月' in text -> "${LEAP_YEAR}年$text"
            text.count { it == '.' } == 2 && text.all { it == '.' || it.isDigit() } -> "$text$LEAP_YEAR"
            else -> "$text $LEAP_YEAR"
        }
    return parseMessageDate(forValidation)?.let { ArrivalDay(it.month, it.day) }
}

private const val LEAP_YEAR = 2000
private val YEAR = Regex("""\d{4}""")
