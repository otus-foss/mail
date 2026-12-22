package com.otusfoss.mail.core.dates.domain

/**
 * The new day a sentence gives a visit: "rescheduled to", "wurde auf den … verschoben". It counts
 * beside the old day too, as in "from 9 to 16 February", where the columns of a table would not.
 */
internal fun DateLine.movedMentions(context: SourceContext): List<Mention> =
    dates.mapNotNull { date -> movedCue(date, context)?.let { mention(date, it, follows = false, context) } }

private fun DateLine.movedCue(
    date: WrittenDate,
    context: SourceContext,
): Cue? {
    val around = sentence(date.range)
    val start = minOf(around.first, date.range.first)
    val head = folded.substring(start, date.range.first)
    val sentence = folded.substring(start, around.last + 1)
    val found = MOVED_TO.find(head) ?: ON_THE.find(head)?.takeIf { movedAfter(date) } ?: return null
    val settled =
        !UNSETTLED.containsMatchIn(sentence) &&
            VISIT.containsMatchIn("${context.subject} $sentence")
    val range = start + found.range.first until date.range.first
    return Cue(DateKind.Event, range, anew = true).takeIf { settled }
}

/** German puts the verb behind the day: "auf den 28. Januar verschoben". */
private fun DateLine.movedAfter(date: WrittenDate): Boolean {
    val after = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return MOVED_AFTER.matchesAt(folded, after)
}

private val MOVED_TO =
    Regex(
        """(?<![\p{L}])(?:rescheduled|moved|postponed|changed|brought forward|put back|verlegt|verschoben|""" +
            """reportee?|deplacee?|avancee?|decalee?|spostat[oa]|rinviat[oa]|anticipat[oa]|posticipat[oa])""" +
            """(?![\p{L}])[^!?;]{0,60}?(?<![\p{L}])(?:to|auf|au|al|a)(?: den| the)?,? (?:\p{L}{2,12},? )?$""",
    )
private val ON_THE = Regex("""(?<![\p{L}])auf(?: den)?,? (?:\p{L}{2,12},? )?$""")
private val MOVED_AFTER = Regex("""(?: um [\d:. ]{1,8}(?:uhr)?)? (?:verschoben|verlegt)(?![\p{L}])""")

/** A change that may happen, or did not, or is only offered. */
private val UNSETTLED =
    Regex(
        """[?]|n't|(?<![\p{L}])(?:can|could|may|might|if|not|cannot|falls|wenn|kann|konnen|nicht|si|se|pas|non|""" +
            """puo|peut|pouvez)(?![\p{L}])""",
    )
private val VISIT =
    Regex(
        """(?<![\p{L}])(?:appointment|booking|reservation|visit|consultation|interview|lesson|class|session|""" +
            """table|flight|$TERMIN|besuch|kurs|rendez-vous|seance|cours|vol|appuntamento|prenotazione|""" +
            """visita|lezione|volo)(?![\p{L}])""",
    )
