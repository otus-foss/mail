package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.text.folded

/**
 * What stands beside a clock that says nothing about when a booking starts: a gate, the doors, a
 * desk, an order, or a deadline. A stay starts with its check-in, and only a trip has an arrival
 * that is not its start.
 */
internal enum class StartWords(
    others: String,
) {
    Stay(""),
    Visit("|$CHECK_IN"),
    Trip("|$CHECK_IN|$ARRIVAL"),
    ;

    private val named = Regex("""(?<![\p{L}])(?:($SIDE$others)|(?:$START))""")

    /** Whether the last of these words in [lead] is one that says nothing about the start. */
    fun isSide(lead: String): Boolean =
        named
            .findAll(lead)
            .lastOrNull()
            ?.groups
            ?.get(1) != null
}

internal val ReservationType.startWords: StartWords
    get() =
        when {
            isTrip -> StartWords.Trip
            this == ReservationType.LodgingReservation -> StartWords.Stay
            else -> StartWords.Visit
        }

/**
 * This text with spaces where it prints a clock that says nothing about a start by [words]. A clock
 * is named by what stands before it on its line, by the label on the line above when nothing does,
 * or by "doors" right after it. The second clock of a range goes the way of the first.
 */
internal fun String.withoutSideClocks(words: StartWords): String {
    var label = ""
    return lines().joinToString("\n") { line ->
        val folded = line.folded()
        val cleared = line.withoutSideClocks(folded, label, words)
        if (folded.isNotBlank()) label = folded.takeIf { it.length <= LABEL && !CLOCK.containsMatchIn(it) }.orEmpty()
        cleared
    }
}

private fun String.withoutSideClocks(
    folded: String,
    label: String,
    words: StartWords,
): String {
    val cleared = StringBuilder(this)
    var from = 0
    var side = false
    CLOCK.findAll(folded).forEach { clock ->
        val lead = folded.substring(maxOf(from, clock.range.first - LEAD), clock.range.first)
        val after = DOORS_AFTER.matchAt(folded, clock.range.last + 1)
        side =
            when {
                from > 0 && RANGE_LINK.matches(lead) -> side
                after != null -> true
                else -> words.isSide(lead.sentenceTail(orElse = label.takeIf { from == 0 }.orEmpty()))
            }
        if (side) clock.range.forEach { cleared.setCharAt(it, ' ') }
        from = (after?.range ?: clock.range).last + 1
    }
    return cleared.toString()
}

/** The last sentence of this lead, or [orElse] when the lead has no word. A dot after a digit ends none. */
private fun String.sentenceTail(orElse: String): String =
    if (none { it.isLetter() }) orElse else SENTENCE_END.split(this).last()

private const val LEAD = 80
private const val LABEL = 30

private const val CHECK_IN = """check[ -]?in|enregistrement|accettazione"""
private const val ARRIVAL = """arriv|ankunft"""
private const val SIDE =
    """gates?(?![\p{L}])|boarding|embarquement|imbarco|doors?(?![\p{L}])|einlass|turoffnung|saaloffnung|""" +
        """portes?(?![\p{L}])|desk(?![\p{L}])|schalter|guichet|sportello|""" +
        """order(?: placed| received| date| time| made| on| at)(?![\p{L}])|ordered|bestellt|bestellzeit|""" +
        """bestellung (?:vom|eingegangen|aufgegeben)|commande (?:passee|du|le)|ordine (?:effettuato|del|ricevuto)|""" +
        """cancel|stornier|storno|annul|disdett|disdir|""" +
        // "Open Air" is a festival, so "open" counts only where a time follows it.
        """opens(?![\p{L}])|opening|open(?= ?(?:until|from|till|daily|:)| ?$)|geoffnet|offnet|offnungszeit|""" +
        """ouvert|apert|closes|closing|closed|schliess|\p{L}{0,20}schluss|ferm(?:e|es|eture)(?![\p{L}])|""" +
        """chiud|chiusur"""
private const val START =
    """depart|dep(?![\p{L}])|leaves|start|begin|show(?![\p{L}])|abfahrt|abflug|ab(?![\p{L}])|debut|""" +
        """partenza|inizio|pick[ -]?up|abholung|table(?![\p{L}])|tisch"""

/** A clock as mail writes it, with its minutes or its half of the day; a date's day and month are none. */
private val CLOCK =
    Regex(
        """(?<![\d.,:'])(?:\d{1,2}(?:[:.]|h)\d\d|\d{1,2} ?(?:uhr|h|am|pm|a\.m\.|p\.m\.)(?![\p{L}]))""" +
            """(?![.:]?\d)""",
    )

/** "19:00 doors", "19:00 Uhr Einlass"; not "20:00 Doors 19:00", where the word names the next clock. */
private val DOORS_AFTER = Regex(""" ?(?:uhr )?\(?(?:doors|einlass|turoffnung|boarding)(?![\p{L}])(?! ?:? ?\d)""")
private val RANGE_LINK = Regex(""" ?(?:uhr )?(?:-|–|—|bis|to|until|till|a|au|alle) ?""")
private val SENTENCE_END = Regex("""(?<=[\p{L}]{2})[.!?] """)
