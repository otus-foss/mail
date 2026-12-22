package com.otusfoss.mail.core.dates.domain

/**
 * Whether the label at [range] is a table's cell: it opens its line, its date follows directly, and
 * the line holds nothing else than the date, a time and a word or two in brackets.
 */
internal fun DateLine.isCell(range: IntRange): Boolean {
    val date = dates.firstOrNull { it.range.first > range.last } ?: return false
    return folded.substring(0, range.first).all { it in BETWEEN_CELLS } &&
        folded.substring(range.last + 1, date.range.first).all { it in BETWEEN_CELLS } &&
        endsRow(date)
}

/**
 * The visit of a "Date" row with a "Time" row under it, which a table of an appointment or a booking
 * prints. A subject that speaks of an order or a bill makes the same rows about something else.
 */
internal fun timedRows(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val line = lines[index]
    val label = DATE_ROW.find(line.folded)?.takeIf { speaksOfAVisit(context.subject) } ?: return emptyList()
    val date = line.dates.singleOrNull()?.takeIf { line.fillsRow(label.range.last, it) }
    val time = lines.getOrNull(index + 1)?.rowTime()
    val days = date?.let { possibleDays(it, context.arrived, DateKind.Event) }
    return if (date == null || time == null || days == null) {
        emptyList()
    } else {
        val words = line.quote(label.range, date.range, date.range.last + 1, follows = false)
        listOf(Mention(DateKind.Event, days, time, words))
    }
}

private fun speaksOfAVisit(subject: String): Boolean =
    VISIT_SUBJECT.containsMatchIn(subject) && !OTHER_SUBJECT.containsMatchIn(subject)

/** Whether [date] stands right after the label that ends at [label], with nothing more on the row. */
private fun DateLine.fillsRow(
    label: Int,
    date: WrittenDate,
): Boolean = date.range.first <= label + 1 && endsRow(date)

private fun DateLine.endsRow(date: WrittenDate): Boolean {
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return ROW_END.matches(folded.substring(end))
}

private fun DateLine.rowTime(): EventTime? = TIME_ROW.find(folded)?.let { timeAfter(it.range.last) }

private const val BETWEEN_CELLS = " *-•|>·"
private val ROW_END = Regex("""[ |.)]{0,4}(?:\([^()]{1,25}\))?[ |.]{0,4}""")
private val DATE_ROW =
    Regex(
        """^(?:visit date|date of visit|besuchsdatum|date de la visite|data della visita|date|datum|data)""" +
            """(?![\p{L}])[ :|]{0,4}""",
    )
private val TIME_ROW =
    Regex("""^(?:entry time|time|zeit|uhrzeit|einlass|heure|ora|doors(?: open)?)(?![\p{L}])[ :|]{0,3}""")
private val VISIT_SUBJECT =
    Regex(
        """appointment|reservation|booking|\p{L}{0,20}termin|reservierung|buchung|rendez-vous|""" +
            """appuntamento|prenotazione|visit|besuch|visite|visita|""" +
            """(?:your|ihre|vos) (?:e-?)?(?:tickets|billets)|i tuoi biglietti""",
    )
private val OTHER_SUBJECT =
    Regex(
        """(?<![\p{L}])(?:order|invoice|delivery|parcel|bestellung|\p{L}{0,20}rechnung|lieferung|""" +
            """commande|facture|livraison|ordine|fattura|consegna)""",
    )
