package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDate

internal fun parseMessageDate(written: String): LocalDate? =
    ISO_DATE.find(written)?.destructured?.let { (year, month, day) -> date(year, month, day) }
        ?: CHINESE_DATE.find(written)?.destructured?.let { (year, month, day) -> date(year, month, day) }
        ?: DOTTED_DATE.find(written)?.destructured?.let { (day, month, year) -> date(year, month, day) }
        ?: slashedDate(written)
        ?: namedMonthDate(written)

/**
 * A date such as "10/17/26", as Proton Mail writes it, read only when one number is past 12 and so
 * can only be the day; "5/6/26" stays as written, since it could be either order.
 */
private fun slashedDate(written: String): LocalDate? {
    val (first, second, year) = SLASHED_DATE.find(written)?.destructured ?: return null
    val fullYear = if (year.length == 2) "20$year" else year
    return when {
        first.toInt() > MONTHS_IN_YEAR -> date(fullYear, second, first)
        second.toInt() > MONTHS_IN_YEAR -> date(fullYear, first, second)
        else -> null
    }
}

/** A date with the month's name, such as "Thu, Oct 10, 2026" or "10 Oct 2026". */
private fun namedMonthDate(written: String): LocalDate? {
    val named = MONTH.findAll(written).toList()
    // French and Italian shorten Tuesday to "mar", as March, so the month that follows a day wins.
    val month =
        (named.firstOrNull { AFTER_DAY.containsMatchIn(written.take(it.range.first)) } ?: named.firstOrNull())
            ?.let { found -> MESSAGE_MONTHS.indexOfFirst { found.groupValues[1].lowercase() in it } + 1 }
    val year = YEAR.find(written)?.value
    val day = DAY.findAll(written).map { it.value }.firstOrNull { it != year }
    return if (month == null || year == null || day == null) null else date(year, month.toString(), day)
}

private fun date(
    year: String,
    month: String,
    day: String,
): LocalDate? = runCatching { LocalDate(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()

private val ISO_DATE = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
private val CHINESE_DATE = Regex("""(?<!\d)(\d{4})年(\d{1,2})月(\d{1,2})日""")
private val DOTTED_DATE = Regex("""\b(\d{1,2})\.(\d{1,2})\.(\d{4})\b""")
private val SLASHED_DATE = Regex("""\b(\d{1,2})/(\d{1,2})/(\d{4}|\d{2})\b""")
private const val MONTHS_IN_YEAR = 12

/** The names of each month, January first, in the languages mail is dated in. */
internal val MESSAGE_MONTHS =
    listOf(
        "jan|january|januar|jänner|jän|janv|janvier|gen|gennaio|januari|ene|enero|janeiro|stycznia",
        "feb|february|februar|feber|fév|févr|février|febbraio|februari|febrero|fev|fevereiro|lutego",
        "mar|march|mär|mrz|märz|maerz|mars|marzo|mrt|maart|março|marca",
        "apr|april|avr|avril|aprile|abr|abril|kwietnia",
        "may|mai|mag|maggio|mei|mayo|maio|maja",
        "jun|june|juni|juin|giu|giugno|junio|junho|czerwca",
        "jul|july|juli|juil|juill|juillet|lug|luglio|julio|julho|lipca",
        "aug|august|août|ago|agosto|augustus|sierpnia",
        "sep|sept|september|septembre|set|sett|settembre|septiembre|setiembre|setembro|września",
        "oct|october|okt|oktober|octobre|ott|ottobre|octubre|out|outubro|października",
        "nov|november|novembre|noviembre|novembro|listopada",
        "dec|december|dez|dezember|déc|décembre|dic|dicembre|diciembre|dezembro|grudnia",
    ).map { it.split('|') }
internal val MESSAGE_MONTH_NAMES = MESSAGE_MONTHS.flatten().joinToString("|")
private val MONTH = Regex("""\b($MESSAGE_MONTH_NAMES)\b""", RegexOption.IGNORE_CASE)
private val YEAR = Regex("""\b\d{4}\b""")
private val DAY = Regex("""(?<![:\d])\b\d{1,2}\b(?![:\d])""")
private val AFTER_DAY = Regex("""(?<![:\d])\b\d{1,2}(?:er|\.)?\s+(?:de\s+)?$""")
