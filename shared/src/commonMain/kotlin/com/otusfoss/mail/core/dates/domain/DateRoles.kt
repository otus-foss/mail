package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** Whether [date] is a document's own, such as an invoice's, which is never what a mail is about. */
internal fun DateLine.isDocumentDate(date: WrittenDate): Boolean = DOCUMENT.containsMatchIn(headOf(date))

/** "You get a text, for example: 'Appointment confirmed: …'" shows what one looks like. */
internal fun DateLine.isAnExample(date: WrittenDate): Boolean =
    EXAMPLE.containsMatchIn(folded.substring(sentence(date.range).first, date.range.first))

/** Whether "vom", "of" or "since" leads to [date], so a phrase after it speaks of something dated then. */
internal fun DateLine.isDatedFrom(date: WrittenDate): Boolean = DATED_FROM.containsMatchIn(headOf(date))

/**
 * Whether the words before [date] make it a start or a last day, which is no renewal and no end of a
 * trial: "from 1 February", "cancel by 31 January". Words of the phrase at [cue] do not count.
 */
internal fun DateLine.isStartOrLimit(
    date: WrittenDate,
    cue: IntRange,
): Boolean {
    val afterCue = if (cue.last < date.range.first) cue.last + 1 else 0
    return START_OR_LIMIT.containsMatchIn(headOf(date, afterCue))
}

private fun DateLine.headOf(
    date: WrittenDate,
    notBefore: Int = 0,
): String = folded.substring(maxOf(notBefore, date.range.first - HEAD), date.range.first)

private const val HEAD = 40

/** The last one is a bracket behind a document's number: "Invoice #1021 (January 20, 2027)". */
private val DOCUMENT =
    Regex(
        """(?:(?<![\p{L}])(?:rechnungsdatum|ausstellungsdatum|belegdatum|invoice date|statement date|""" +
            """(?<!next )bill date|""" +
            """date of issue|issue date|issued(?: on)?|dated|date de (?:la )?facture|date d'emission|emise? le|""" +
            """data (?:della )?fattura|data di emissione|emess[ao] il)""" +
            """|^(?:datum|date|data)(?= ?:? ?$)""" +
            """|(?<![\p{L}])(?:invoice|rechnung|facture|fattura|bill|statement)[^.!?,]{0,20}\() ?:? ?$""",
    )

private val DATED_FROM = Regex("""(?<![\p{L}])(?:vom|von|of|from|du|del|dal|seit|since) $""")

private val START_OR_LIMIT =
    foldedRegex(
        """(?<![\p{L}])(?:until|by|before|from|starting|since|as of|started|starts|begins|beginning|signed up|""" +
            """ab|bis|spätestens|seit|beginnt|begonnen|avant|a partir du|a compter du|depuis|""" +
            """jusqu'au|commence|entro|dal|a partire dal|fino al|inizia|iniziato)""" +
            """(?: (?:on|am|dem|den|zum|le|il|the|der|giorno))? ?:? ?$""",
    )

private val EXAMPLE =
    wholeWords(
        listOf("for example", "for instance", "zum beispiel", "beispielsweise", "par exemple") +
            listOf("per esempio", "ad esempio"),
    )
