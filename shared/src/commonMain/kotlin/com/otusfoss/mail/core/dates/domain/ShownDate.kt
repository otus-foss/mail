package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/** The dates a mail gives as a whole, for when no phrase in it names a visit's. */
internal fun wholeMailDates(
    sources: List<List<DateLine>>,
    context: SourceContext,
): List<Mention> {
    val lines = sources.flatten()
    val ahead =
        lines
            .flatMap { it.dates }
            .flatMap { possibleDays(it, context.arrived, DateKind.Event).orEmpty() }
            .filter { it > context.arrived }
            .toSet()
    return sources.flatMap { shownDates(it, context, ahead) } +
        outingDates(lines, context).ifEmpty { settledDates(lines, context) } +
        promisedDates(lines, context, ahead)
}

/**
 * The show of a ticket or a registration: a date alone on its line, with a weekday or a time, under a
 * line that names something. Only when the subject speaks of a booking and the mail names no other
 * day [ahead], since a date on its own says nothing else.
 */
private fun shownDates(
    lines: List<DateLine>,
    context: SourceContext,
    ahead: Set<LocalDate>,
): List<Mention> {
    if (ahead.size != 1 || !speaksOfABooking(context)) return emptyList()
    var above: DateLine? = null
    return lines.mapNotNull { line ->
        val found = line.takeIf { above?.namesSomething() == true }?.shown(context)
        if (line.text.isNotBlank()) above = line
        found
    }
}

/** A subject that says so, or a mail that names the reader's seat, whatever "order" it calls it. */
private fun speaksOfABooking(context: SourceContext): Boolean {
    val seated = context.words.seated && !speaksOfParcels(context.subject, ticketed = true)
    val subject = if (seated) ORDERS.replace(context.subject, " ") else context.subject
    return (seated || BOOKED_SUBJECT.containsMatchIn(subject)) && !OTHER_SUBJECT.containsMatchIn(subject)
}

private fun DateLine.namesSomething(): Boolean =
    dates.isEmpty() && text.length <= LONGEST_NAME && !text.trimEnd().endsWith(':') && text.any { it.isUpperCase() }

private fun DateLine.shown(context: SourceContext): Mention? =
    dates.singleOrNull()?.takeIf(::standsAlone)?.let { date ->
        val time = timeAfter(date.range.last)
        val words = quote(date.range, date.range, time?.end ?: (date.range.last + 1), follows = false)
        possibleDays(date, context.arrived, DateKind.Event)?.let { Mention(DateKind.Event, it, time, words) }
    }

/** Whether the line says [date], with a weekday or a time, and nothing else but what is in brackets. */
private fun DateLine.standsAlone(date: WrittenDate): Boolean {
    val time = timeAfter(date.range.last)
    val rest = IN_BRACKETS.replace(text.substring(time?.end ?: (date.range.last + 1)), "")
    val alone = text.substring(0, date.range.first).all { it in AROUND } && rest.all { it in AROUND }
    return alone && (date.weekdays.isNotEmpty() || time != null)
}

private const val LONGEST_NAME = 120
private const val AROUND = " .,;|*-•·()"
private val IN_BRACKETS = Regex("""\([^()]{0,60}\)""")
private val BOOKED_SUBJECT =
    wholeWords(
        listOf("(?:your|deine|ihre|vos|i tuoi|le tue) (?:e-?)?(?:tickets|billets|biglietti)", "booking", "booked") +
            listOf("(?:your seats|vos places|deine plätze|ihre plätze|i tuoi posti)") +
            listOf("\\p{L}{0,12}buchung", "gebucht", "réservation", "prenotazione", "registration", "registered") +
            listOf("anmeldung", "anmeldebestätigung", "inscription", "iscrizione"),
    )
