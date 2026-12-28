package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wordsBefore

/** The dates written in numbers: "2027-01-29", "29.01.2027", "29.1.", "01/29/2027". */
internal fun numericDates(folded: String): List<WrittenDate> =
    ISO.findAll(folded).mapNotNull(::isoDate).toList() +
        DOTTED.findAll(folded).mapNotNull { dottedDate(folded, it) } +
        SLASHED.findAll(folded).mapNotNull(::slashedDate)

private fun isoDate(match: MatchResult): WrittenDate? {
    val (year, month, day) = match.numbers()
    return writtenDate(match.range, listOf(Reading(year, month, day)))
}

/** Dotted dates are day first. Without a year, one beside a currency is an amount. */
private fun dottedDate(
    folded: String,
    match: MatchResult,
): WrittenDate? {
    val numbers = match.numbers()
    val (day, month) = numbers
    val year = numbers.getOrNull(2)?.let { if (it < CENTURY_YEARS) it + CENTURY else it }
    return writtenDate(match.range, listOf(Reading(year, month, day)))
        ?.takeUnless { year == null && besideMoney(folded, match.range) }
        ?.takeUnless { NO_DATE_BEFORE.containsMatchIn(window(folded, match.range.first)) }
}

/** With slashes or dashes the order is open, unless one number can only be a day. */
private fun slashedDate(match: MatchResult): WrittenDate? {
    val (left, right, year) = match.numbers()
    return writtenDate(match.range, listOf(Reading(year, right, left), Reading(year, left, right)))
}

/**
 * The days written as "26/08", with no year. They are too close to a fraction or a house number for a
 * rule to trust, so only the date model gets them, which judges the words around.
 */
internal fun shortSlashedDates(folded: String): List<WrittenDate> =
    SHORT_SLASHED
        .findAll(folded)
        .mapNotNull { match ->
            val (left, right) = match.numbers()
            writtenDate(match.range, listOf(Reading(null, right, left), Reading(null, left, right)))
        }.toList()

/** The numbers a pattern captured, without its separators and the groups that matched nothing. */
private fun MatchResult.numbers(): List<Int> = groupValues.drop(1).mapNotNull { it.trim().toIntOrNull() }

private fun besideMoney(
    folded: String,
    range: IntRange,
): Boolean =
    MONEY_BEFORE.containsMatchIn(window(folded, range.first)) ||
        FRANCS_OWED.containsMatchIn(folded.wordsBefore(range.first, LABEL_WINDOW)) ||
        (MONEY_AFTER.matchesAt(folded, range.last + 1) && !isDueBeforeASum(folded, range))

/** "Fällig am 29.01. CHF 120.00": the currency opens a sum of its own, so the date keeps its due phrase. */
private fun isDueBeforeASum(
    folded: String,
    range: IntRange,
): Boolean =
    SUM_AFTER.matchesAt(folded, range.last + 1) &&
        DUE_BEFORE.containsMatchIn(folded.wordsBefore(range.first, LABEL_WINDOW))

/** What stands just before [start]. */
private fun window(
    folded: String,
    start: Int,
): String = folded.wordsBefore(start, WINDOW)

private const val CENTURY = 2000
private const val CENTURY_YEARS = 100
private const val WINDOW = 10
private const val LABEL_WINDOW = 30

/** A machine's stamp keeps its clock and zone inside the date: "2027-01-29T00:00:00Z". */
private val ISO =
    Regex("""(\d{4})([-/])(\d{2})\2(\d{2})(?:t\d\d:\d\d(?::\d\d(?:\.\d{1,3})?)?(?:z|[+-]\d\d:?\d\d)?)?""")

/** A two-digit year sticks to its dot, so "29.01. 14 Uhr" has no year. */
private val DOTTED = Regex("""(\d{1,2})\. ?(\d{1,2})\.(?:( ?(?:19|20)\d\d)|(\d\d))?""")
private val SLASHED = Regex("""(\d{1,2})([/-])(\d{1,2})\2((?:19|20)\d\d)""")

private val SHORT_SLASHED = Regex("""(\d{1,2})/(\d\d)(?![/\d])""")

private val MONEY_BEFORE = Regex("""(?:chf|eur|usd|gbp|€|\$|£) ?$""")
private val MONEY_AFTER = Regex(""" ?(?:chf|eur|usd|gbp|€|\$|£|euros?|franken)""")

private val SUM_AFTER = Regex(""" ?(?:chf|eur|usd|gbp|€|\$|£) ?\d""")
private val DUE_BEFORE =
    foldedRegex("""(?<![\p{L}])(?:fällig(?: am| bis| per)?|zahlbar(?: am| bis)?|due(?: on| by)?)[ :]{1,2}$""")

/** "Betrag fällig: Fr. 29.01." is francs, though "Fr." is a Friday elsewhere. */
private val FRANCS_OWED =
    Regex(
        """(?<![\p{L}])\p{L}{0,12}(?:betrag|summe|total|saldo|amount|balance|montant|importo)""" +
            """(?: \p{L}{2,8})?:? ?fr\. ?$""",
    )

/** Words that make the numbers after them a section, a version or an address. */
private val NO_DATE_BEFORE = Regex("""(?:§|(?<![\p{L}])(?:version|v\.|kapitel|chapter|section|ip)) ?$""")
