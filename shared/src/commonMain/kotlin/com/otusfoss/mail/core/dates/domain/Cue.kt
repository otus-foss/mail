package com.otusfoss.mail.core.dates.domain

/** What a phrase still needs before it says anything about a date beside it. */
internal enum class Need {
    Nothing,

    /** A sentence that asks to pay or hand in by then, as "by" and "bis" do. */
    Asking,

    /** As [Asking], or a phrase that stands as a label: "Reply by: 29 January". */
    Ask,

    /** A word about a bill on the line or in the subject, since "scadenza" also means expiry. */
    Bill,

    /** No word for a contract or a card in the sentence or the subject, which expire. */
    Term,

    /** A word only a subscription has anywhere in the mail, or "plan" or its kin close by. */
    Subscription,

    /**
     * A day after the mail arrived, where a visit is named and no sign-in or payment: "When:" stands
     * over the moment an alert or a water cut happens, too.
     */
    Moment,

    /** A mail about a trip or a stay, or with a second label of one. */
    Trip,

    /** A mail about a car. */
    Car,
}

/**
 * A phrase at [range] of a line, saying that a date beside it is a date of [kind]. [follows] is what
 * must come right after the date, as in "läuft am … ab". An [amount] phrase may have an amount
 * after it that looks like a date without a year. A [stay] phrase names a day of a stay or a trip,
 * of which the earliest counts, and one that [leaves] gives the time when both fall on it. An [anew]
 * phrase says where a visit went, which replaces every other day of it. [time] is one already read
 * where the phrase's own place would not give it.
 */
internal data class Cue(
    val kind: DateKind,
    val range: IntRange,
    val need: Need = Need.Nothing,
    val follows: Regex? = null,
    val amount: Boolean = false,
    val stay: Boolean = false,
    val anew: Boolean = false,
    val leaves: Boolean = false,
    val time: EventTime? = null,
)

/** The places of [pattern], one made by [com.otusfoss.mail.core.text.overlappingWords], on this line. */
internal fun DateLine.places(pattern: Regex): List<IntRange> =
    pattern
        .findAll(folded)
        .map { it.range.first until it.range.first + it.groupValues[1].length }
        .toList()

/** Cues of [kind] wherever [pattern] stands. */
internal fun DateLine.cues(
    kind: DateKind,
    pattern: Regex,
    need: Need = Need.Nothing,
    follows: Regex? = null,
): List<Cue> = places(pattern).map { Cue(kind, it, need, follows) }

/** Whether a colon follows the phrase at [range], or the border of its cell, which reads as one. */
internal fun DateLine.hasColonAfter(range: IntRange): Boolean =
    COLON.matchesAt(folded, range.last + 1) || endsItsCell(range)

/** Whether nothing stands after [range] in its cell, and another cell of the row holds something. */
private fun DateLine.endsItsCell(range: IntRange): Boolean {
    val at = cells.indexOfFirst { range.last in it }
    return at >= 0 &&
        folded.substring(range.last + 1, cells[at].last + 1).isBlank() &&
        (at + 1..cells.lastIndex).any { !cells[it].isEmpty() }
}

/** Whether the phrase at [range] is a label: it opens the line, or a colon follows it. */
internal fun DateLine.isLabel(range: IntRange): Boolean =
    hasColonAfter(range) || folded.substring(0, range.first).all { it in BULLETS }

/**
 * A phrase in two parts: a [head] and, at most [most] words later in the same sentence, a [tail],
 * with no date and none of [barred] between them.
 */
internal fun DateLine.spanCues(
    kind: DateKind,
    head: Regex,
    tail: Regex,
    most: Int,
    barred: Regex,
): List<Cue> {
    val tails = places(tail)
    return places(head).flatMap { start ->
        val from = tails.binarySearch { it.first.compareTo(start.last + 1) }.let { if (it < 0) -it - 1 else it }
        tails
            .asSequence()
            .drop(from)
            .takeWhile { it.first - start.last <= LONGEST_SPAN }
            .filter { holds(start.last + 1, it.first, most, barred) }
            .map { Cue(kind, start.first..it.last) }
            .toList()
    }
}

/** Whether what stands from [from] until [until] may be part of one phrase. */
private fun DateLine.holds(
    from: Int,
    until: Int,
    most: Int,
    barred: Regex,
): Boolean {
    val between = folded.substring(from, until)
    return between.split(' ').count { it.isNotEmpty() } <= most &&
        !barred.containsMatchIn(between) &&
        sentence(from until from).last >= until &&
        dates.none { it.range.first in from until until }
}

private const val LONGEST_SPAN = 90
private const val BULLETS = " *-•|>·"
private val COLON = Regex(""" ?:""")
