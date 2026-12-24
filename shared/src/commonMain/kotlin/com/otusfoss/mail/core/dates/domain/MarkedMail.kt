package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/*
 * A mail as the date model reads it. The model never sees how a day is written: each one is a single
 * mark, so it judges the words around it, and it can only point at a day the finder has read. The
 * model is trained on what this file gives, so a change here asks for a new model.
 */

/** A day still to come that [date] writes on [line], and where its mark stands in the passage. */
internal class MarkedDay(
    val line: DateLine,
    val date: WrittenDate,
    val day: LocalDate,
    val place: Int,
)

/** A part of a mail, short enough to be read at once, with the [days] in it that are to be judged. */
internal class Passage(
    val text: String,
    val days: List<MarkedDay>,
)

/** The passages of [mail] around its days still to come; none when it names no such day, or too many. */
internal fun passages(mail: DateMail): List<Passage> {
    val title = marked(headingLines(mail.subject), mail.arrived)
    val body = mail.bodies.map { marked(it, mail.arrived) }.maxByOrNull { it.days.size }
    val whole = if (body == null) title else title + body
    return whole
        .takeIf { it.days.size <= MOST_DAYS }
        ?.cut(title.text.length)
        ?.takeIf { it.size <= MOST_PASSAGES }
        .orEmpty()
}

private operator fun Passage.plus(other: Passage): Passage =
    Passage(text + other.text, days + other.days.map { it.movedBy(text.length) })

private fun MarkedDay.movedBy(by: Int): MarkedDay = MarkedDay(line, date, day, place + by)

/** These lines with each written day as a mark. */
private fun marked(
    lines: List<DateLine>,
    arrived: LocalDate,
): Passage {
    val days = mutableListOf<MarkedDay>()
    val text =
        buildString {
            lines.filter { it.text.isNotBlank() }.forEach { line ->
                var from = 0
                line.datesWithStarts().forEach { date ->
                    append(line.text.substring(from, date.range.first).withoutMarks())
                    val day = possibleDays(date, arrived, DateKind.Event)?.singleOrNull()?.takeIf { it > arrived }
                    if (day != null) days += MarkedDay(line, date, day, length)
                    append(if (day == null) OTHER_DAY else DAY_AHEAD)
                    from = date.range.last + 1
                }
                append(line.text.substring(from).withoutMarks()).append('\n')
            }
        }
    return Passage(text, days)
}

private fun String.withoutMarks(): String = replace(DAY_AHEAD, ' ').replace(OTHER_DAY, ' ')

/**
 * The dates of this line with those written as "26/08", and the bare number that opens a stretch of
 * days: the 17 of "dal 17 al 24 luglio".
 */
private fun DateLine.datesWithStarts(): List<WrittenDate> {
    val all = shortSlashedDates(folded).let { if (it.isEmpty()) dates else writtenDates(text, folded, it) }
    return all.flatMapIndexed { index, date ->
        val before = all.getOrNull(index - 1)?.range?.last ?: -1
        listOfNotNull(dayNumberBefore(date)?.takeIf { !date.inTurn && it.range.first > before }, date)
    }
}

/** A long mail in parts; its title ends at [head]. */
private fun Passage.cut(head: Int): List<Passage> =
    when {
        days.isEmpty() -> emptyList()
        text.length <= LONGEST -> listOf(this)
        else -> parts(text.substring(0, minOf(head, LONGEST_TITLE)))
    }

/** Each part holds the [title] and the words around some days. */
private fun Passage.parts(title: String): List<Passage> =
    buildList {
        var left = days
        while (left.isNotEmpty()) {
            val first = left.first().place
            val from = if (first < title.length) 0 else text.wordAt(maxOf(title.length, first - AROUND))
            val until = text.wordAt(minOf(text.length, first + AROUND))
            val (here, later) = left.partition { it.place <= first + SAME_PASSAGE && it.place < until }
            val lead = if (from == 0) "" else title
            add(Passage(lead + text.substring(from, until), here.map { it.movedBy(lead.length - from) }))
            left = later
        }
    }

/** The start of the word that [at] stands in. */
private fun String.wordAt(at: Int): Int =
    if (at >= length) length else (at downTo maxOf(0, at - LONGEST_WORD)).firstOrNull { get(it).isWhitespace() } ?: at

/** Stands for a day still to come, which the model judges. */
internal const val DAY_AHEAD = '\uE000'

/** Stands for a day that is over, today, or in doubt. */
internal const val OTHER_DAY = '\uE001'

/** A mail that names more days ahead is a calendar or a price list. */
private const val MOST_DAYS = 12

/** Days all over a long mail are a programme. Each passage also takes the model up to a second or two. */
private const val MOST_PASSAGES = 4
private const val LONGEST = 1200
private const val AROUND = 550
private const val SAME_PASSAGE = 300
private const val LONGEST_TITLE = 100
private const val LONGEST_WORD = 40
