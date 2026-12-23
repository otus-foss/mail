package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A moved visit's new day in a block: "Neues Datum" over its day, or "Ecco il nuovo appuntamento" over
 * "Giorno … / Ora …". The words for the move take the old day, so the new one has to be marked as new.
 */

/** This mention of the block's day on the line [at] of [lines], marked when a visit moved there. */
internal fun Mention.markedIfMovedTo(
    lines: List<DateLine>,
    at: Int,
    context: SourceContext,
): Mention = if (lines.isMovedTo(at, context)) asNew() else this

/**
 * Whether the block's day on the line [at] is where a visit went: the subject or a sentence says that
 * something moved, a line at the day or above it announces what is new, and nothing there asks or
 * offers.
 */
private fun List<DateLine>.isMovedTo(
    at: Int,
    context: SourceContext,
): Boolean {
    val near = subList(maxOf(0, at - LINES_ABOVE), minOf(size, at + 2)).map { it.folded }
    return near.any(ANNOUNCES_NEW::containsMatchIn) &&
        near.none { it.contains('?') || A_PROPOSAL.containsMatchIn(it) || OF_THE_OLD_DAY.containsMatchIn(it) } &&
        (saysMoved(context.subject) || any { saysMoved(it.folded) })
}

/** A deadline, a payment or a parcel that moves takes no visit along. */
private fun saysMoved(words: String): Boolean =
    MOVED_WORD.containsMatchIn(words) && !NO_VISIT.containsMatchIn(words) && !WOULD_MOVE.containsMatchIn(words)

private val MOVED_WORD =
    foldedRegex(
        """(?<![\p{L}])(?:(?:re)?scheduled?|move|moved|postponed|verschoben|verschiebung|verschieben|verlegt|""" +
            """terminänderung|spostat[oaie]|rinviat[oaie]|posticipat[oaie]|anticipat[oaie]|reportee?s?|""" +
            """repoussee?s?|deplacee?s?|decalee?s?|changement de date|spostare|rinviare|posticipare|anticipare|""" +
            """reporter|repousser|deplacer|decaler)(?![\p{L}])""",
    )

private val ANNOUNCES_NEW =
    foldedRegex(
        """(?<![\p{L}])(?:(?:new|neue[rns]?|nouveaux?|nouvel(?:le)?s?|nuov[oaie]) (?:visit|date|day|time|""" +
            """details|datum|termin|tag|angaben|appuntamento|data|giorno|orario|rendez-vous|horaire|visite|""" +
            """visita|slot|appointment)|ersatz(?:datum|termin))(?![\p{L}])""",
    )

/** A new day that waits for the reader's yes. */
internal val A_PROPOSAL =
    foldedRegex(
        """(?<![\p{L}])(?:suggest\p{L}{0,4}|propo[sn]\p{L}{0,6}|vorschlag\p{L}{0,4}|vorschläge|to be confirmed|""" +
            """noch offen)(?![\p{L}])""",
    )

private val OF_THE_OLD_DAY =
    foldedRegex("""(?<![\p{L}])(?:old|previous|bisher\p{L}{0,3}|ancien\p{L}{0,3}|vecchi[oa]|precedente)(?![\p{L}])""")

private val WOULD_MOVE =
    foldedRegex(
        """(?<![\p{L}])(?:if|falls|wenn|si vous|se (?:vuoi|desidera|desideri)|would|könnten|sollten|""" +
            """pourrions|devrions|dovremmo|potremmo)(?![\p{L}])""",
    )

private const val LINES_ABOVE = 4
