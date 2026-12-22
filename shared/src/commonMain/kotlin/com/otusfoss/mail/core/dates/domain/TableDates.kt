package com.otusfoss.mail.core.dates.domain

/**
 * Whether the label at [range] is a table's cell: it opens its line, its date follows directly, and
 * the line holds nothing else than the date, a time and a word or two in brackets.
 */
internal fun DateLine.isCell(range: IntRange): Boolean {
    val date = dates.firstOrNull { it.range.first > range.last } ?: return false
    val linked = LINK.replaceFirst(folded.substring(range.last + 1, date.range.first), "")
    return folded.substring(0, range.first).all { it in BETWEEN_CELLS } &&
        linked.all { it in BETWEEN_CELLS } &&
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
    val label = DATE_ROW.find(line.folded)?.takeIf { speaksOfAVisit(context) } ?: return emptyList()
    val date = line.dates.singleOrNull()?.takeIf { line.fillsRow(label.range.last, it) && !paidFor(lines, index) }
    val time = lines.getOrNull(index + 1)?.rowTime()
    val days = date?.let { possibleDays(it, context.arrived, DateKind.Event) }
    return if (date == null || time == null || days == null) {
        emptyList()
    } else {
        val words = line.quote(label.range, date.range, date.range.last + 1, follows = false)
        listOf(Mention(DateKind.Event, days, time, words))
    }
}

/** The subject names the visit, or a heading in the mail's first lines does. */
private fun speaksOfAVisit(context: SourceContext): Boolean =
    !OTHER_SUBJECT.containsMatchIn(context.subject) &&
        (VISIT_SUBJECT.containsMatchIn(context.subject) || VISIT_SUBJECT.containsMatchIn(context.words.opening))

/** A sum beside the rows makes them a slip's or a statement's: when something was bought. */
private fun paidFor(
    lines: List<DateLine>,
    index: Int,
): Boolean =
    (index - ROWS_AROUND..index + ROWS_AROUND)
        .mapNotNull(lines::getOrNull)
        .any { SUM.containsMatchIn(it.folded) }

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

/** "Hinfahrt am", "Départ le". */
private val LINK = Regex("""^ (?:am|on|le|il)(?= )""")
private val ROW_END = Regex("""[ |.)]{0,4}(?:\([^()]{1,25}\))?[ |.]{0,4}""")
private val DATE_ROW =
    Regex(
        """^(?:visit date|date of visit|besuchsdatum|date de la visite|data della visita|date|datum|data|""" +
            """appointment|termin|rendez-vous|appuntamento)""" +
            """(?![\p{L}])[ :|]{0,4}""",
    )
private val TIME_ROW =
    Regex("""^(?:entry time|time|zeit|uhrzeit|einlass|heure|ora|doors(?: open)?)(?![\p{L}])[ :|]{0,3}""")
private val VISIT_SUBJECT =
    Regex(
        """(?<![\p{L}])(?:appointment|reservation|booking|$TERMIN(?:bestatigung)?|$GERMAN_BOOKING|""" +
            """your table|ihr tisch|votre table|il tuo tavolo|""" +
            """rendez-vous|appuntamento|prenotazione|visit|besuch|visite|visita|""" +
            """(?:your|ihre|vos) (?:e-?)?(?:tickets|billets)|i tuoi biglietti)(?![\p{L}])""",
    )
internal val OTHER_SUBJECT =
    Regex(
        """(?<![\p{L}])(?:order|invoice|delivery|parcel|bestellung|\p{L}{0,20}rechnung|lieferung|""" +
            """commande|facture|livraison|ordine|fattura|consegna|konto|account|survey|feedback|system|""" +
            """maintenance|wartung)""",
    )

private const val ROWS_AROUND = 3

/** Not a price alone, which a ticket prints too. */
private val SUM = Regex("""(?<![\p{L}])(?:total|amount|betrag|summe|montant|importo|totale)(?![\p{L}])""")
