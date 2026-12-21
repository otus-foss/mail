package com.otusfoss.mail.core.messages.domain.quotes

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.mail.core.messages.domain.parseMessageDate

/** [written] as "10 Oct 2026, 17:50" when it names a day, month, and year; otherwise as written. */
internal fun fullDateLabel(written: String): String =
    parseMessageDate(written)?.let { day ->
        QUOTE_DATES.formatNamedDay(day, withYear = true) + TIME.find(written)?.let { ", ${it.value}" }.orEmpty()
    } ?: written

/** [written] as "10 Oct" when it names a day, month, and year; otherwise as written. */
internal fun dateLabel(written: String): String = parseMessageDate(written)?.let(QUOTE_DATES::formatNamedDay) ?: written

// Quote headers are read while the message is parsed, away from the user's date format, so they
// name the day first as before. Following the format needs a QuoteHeader that keeps the date.
private val QUOTE_DATES = DateFormatter(DateFormatPreference.DayMonthYearDots)

/** A time of day as mail apps write it, such as "17:50" or "5:50 PM". */
internal val TIME = Regex("""\d{1,2}:\d{2}(?::\d{2})?(?:\s?[AaPp]\.?[Mm]\.?)?""")
