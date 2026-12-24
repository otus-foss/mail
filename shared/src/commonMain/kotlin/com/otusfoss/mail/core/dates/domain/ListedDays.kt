package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wordsBefore

/*
 * A list of days writes its month and its year once: "les mercredis 5, 12 et 19 mai 2027", "March 4,
 * 11 and 18". It is one date with all those days, which come one after another, so the first of them
 * that is still to come speaks, and never the last.
 */

/** The [dates] of [folded] with each list of days read as one date. */
internal fun withListedDays(
    folded: String,
    dates: List<WrittenDate>,
): List<WrittenDate> = dates.map { listEndingIn(folded, it) ?: listStartingWith(folded, it) ?: it }

/** "5., 12. und 19. Mai": the days before the one that has the month. */
private fun listEndingIn(
    folded: String,
    last: WrittenDate,
): WrittenDate? {
    val reading = last.readings.singleOrNull()?.takeIf { folded[last.range.first].isDigit() }
    val head = folded.wordsBefore(last.range.first, LONGEST_LIST)
    // "Between 5 and 12 May" is a stretch of days, and no list.
    val list = DAYS_BEFORE.find(head)?.takeUnless { STRETCH.containsMatchIn(head.substring(0, it.range.first)) }
    if (reading == null || list == null) return null
    val range = last.range.first - list.value.length..last.range.last
    return listOfDays(range, reading, list.value.days() + reading.day, list.value)
}

/** Whether the days after [at] make a list with the one before, so "Jan 4, 11 and 18" has no year 11. */
internal fun startsADayList(
    folded: String,
    at: Int,
): Boolean = DAYS_AFTER.matchAt(folded, at)?.let { joinsDays(it.value.days().size + 1, it.value) } == true

/** "March 4, 11 and 18, 2027": the days after the one that has the month. */
private fun listStartingWith(
    folded: String,
    first: WrittenDate,
): WrittenDate? {
    val reading = first.readings.singleOrNull()?.takeIf { it.year == null && !folded[first.range.first].isDigit() }
    val list = DAYS_AFTER.matchAt(folded, first.range.last + 1)
    if (reading == null || list == null) return null
    val year = list.groups[2]?.value?.toInt()
    val days = listOf(reading.day) + checkNotNull(list.groups[1]).value.days()
    return listOfDays(first.range.first..list.range.last, reading.copy(year = year), days, list.value)
}

/**
 * The days of a list in the order they come, each in the month of [shared]. Two days need a word
 * that joins them, as "Room 5, 12 May" is one date.
 */
private fun listOfDays(
    range: IntRange,
    shared: Reading,
    days: List<Int>,
    said: String,
): WrittenDate? =
    days
        .takeIf { it.zipWithNext().all { (one, next) -> one < next } && joinsDays(it.size, said) }
        ?.let { writtenDate(range, it.map { day -> shared.copy(day = day) }) }
        ?.takeIf { it.readings.size == days.size }
        ?.copy(inTurn = true)

/** "… 27. April, jeweils dienstags von 19:00": the words that repeat a list's hour stand between. */
internal fun DateLine.timeAfterList(date: WrittenDate): EventTime? =
    EACH_TIME.matchAt(folded, date.range.last + 1)?.let { timeAfter(it.range.last) }

private fun joinsDays(
    count: Int,
    said: String,
): Boolean = count > 2 || AND.containsMatchIn(said)

private fun String.days(): List<Int> = NUMBER.findAll(this).map { it.value.toInt() }.toList()

private const val LONGEST_LIST = 70

private val EACH_TIME =
    Regex(
        """(?:,? ?(?:jeweils|immer|stets|toujours|sempre|each time|each week|""" +
            """(?:each|every|chaque|ogni) \p{L}{3,10}|""" +
            """montags|dienstags|mittwochs|donnerstags|freitags|samstags|sonntags)){1,3},?""",
    )

private const val ORDINAL = """(?:\.|er|st|nd|rd|th|°|º)?"""
private const val AND_WORDS = """ (?:et|und|sowie|and|e|ed) | ?[&+] ?"""
private const val JOIN = """(?:, ?(?:(?:and|und|et|e) )?|$AND_WORDS)(?:le |il |l'|am |den |der |dem |the )?"""

private val DAYS_BEFORE = Regex("""(?<![\p{L}\d.:/-])(?:\d{1,2}$ORDINAL$JOIN){1,12}$""")
private val DAYS_AFTER =
    Regex("""((?:$JOIN\d{1,2}(?:st|nd|rd|th)?(?![\p{L}\d:]|[./-]\d)){1,12})(?:,? ((?:19|20)\d\d)(?!\d))?""")
private val NUMBER = Regex("""\d{1,2}""")
private val AND = Regex(AND_WORDS)
private val STRETCH = foldedRegex("""(?<![\p{L}])(?:between|zwischen|entre|tra|fra)(?: (?:the|dem|le|il))? ?$""")
