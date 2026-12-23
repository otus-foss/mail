package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/** A date with a phrase beside it: the [days] it can mean, an event's [time], and the [words] around it. */
internal class Mention(
    val kind: DateKind,
    val days: Set<LocalDate>,
    val time: EventTime?,
    val words: DateSource.Words,
    /** Of the days so marked only the earliest speaks, as of a stay or of the books of one loan. */
    val earliest: Boolean = false,
    /** Whether its time is that of leaving or checking in. */
    val leaves: Boolean = false,
    val anew: Boolean = false,
) {
    /** The day a visit moved to. */
    fun asNew(): Mention = Mention(kind, days, time, words, earliest, leaves, anew = true)

    /** A visit with no time of its own takes the one [times] has for its days. */
    fun timedBy(times: Map<Set<LocalDate>, EventTime>): Mention =
        times[days]
            ?.takeIf { kind == DateKind.Event && time == null }
            ?.let { Mention(kind, days, it, words, earliest, leaves, anew) }
            ?: this
}

/** What a source's sentences are judged with: its subject, and whether it speaks of a subscription. */
internal class SourceContext(
    val arrived: LocalDate,
    val subject: String,
    val renews: Boolean,
    val words: MailWords = MailWords(),
    /** The folded lines before and after the one being read. */
    val near: String = "",
    /** The folded line after it. */
    val below: String = "",
) {
    fun renewing(renews: Boolean): SourceContext = SourceContext(arrived, subject, renews, words)

    /** This context for a cell below the [headings] of a table, whose words speak for it too. */
    fun under(headings: DateLine): SourceContext =
        SourceContext(arrived, subject, renews, words, "${headings.folded} $near", below)

    /** This context for the line at [index] of [lines]. */
    fun beside(
        lines: List<DateLine>,
        index: Int,
    ): SourceContext {
        val around = listOfNotNull(lines.getOrNull(index - 1), lines.getOrNull(index + 1))
        val below = lines.getOrNull(index + 1)?.folded.orEmpty()
        return SourceContext(arrived, subject, renews, words, around.joinToString(" ") { it.folded }, below)
    }
}

/** The mentions on each line, and of the dates that stand under their labels, as tables come out. */
internal fun mentions(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    val written =
        lines.indices.filter(lines::hasADayInReach).flatMap {
            val here = context.beside(lines, it)
            val found =
                lines[it].mentions(here) +
                    sentenceAboveMentions(lines, it, here) +
                    labeled(lines, it, here) +
                    headedRows(lines, it, here) +
                    dueBesideSum(lines, it, here)
            // Each row of a course says its own day, and they are sessions of one thing.
            if (lines.isUnderSessionHeadings(it)) found.map(Mention::asSession) else found
        }
    return lines.startingAHire(written + blockDates(lines, context), context)
}

/** Whether the line at [index] or a row under it writes a day, without which no rule here reads one. */
private fun List<DateLine>.hasADayInReach(index: Int): Boolean =
    (index..minOf(index + MOST_TABLE_ROWS, lastIndex)).any { get(it).dates.isNotEmpty() }

private fun DateLine.mentions(context: SourceContext): List<Mention> {
    if (dates.isEmpty()) return emptyList()
    val before = (cuesBefore() + awaitedCues(context)).sortedBy { it.range.first }
    val after = cuesAfter()
    return dates.indices
        .filterNot(::crowded)
        .flatMap { mentionsOf(it, before, after, context) } +
        shapeMentions(context) + movedMentions(context) + homeMentions(context)
}

internal fun DateLine.cuesBefore(): List<Cue> =
    (dueCues() + limitLabelCues() + renewalCues() + trialCues() + eventCues())
        .filterNot { statesTerm(it.range) }
        .sortedBy { it.range.first }

private fun DateLine.cuesAfter(): List<Cue> =
    (dueAfterCues() + renewalAfterCues() + trialAfterCues() + bookingAfterCues()).filterNot { statesTerm(it.range) }

/** Whether another date follows or leads the one at [index] directly, as columns of a table do. */
internal fun DateLine.crowded(index: Int): Boolean =
    listOf(index - 1, index).any { first ->
        val from =
            dates
                .getOrNull(first)
                ?.range
                ?.last
                ?.plus(1) ?: return@any false
        val until = dates.getOrNull(first + 1)?.range?.first ?: return@any false
        until - from in 0..LONGEST_LINK && BETWEEN_DATES.matches(folded.substring(from, until))
    }

/** One mention for each kind the phrases beside the date at [index] give it. */
internal fun DateLine.mentionsOf(
    index: Int,
    before: List<Cue>,
    after: List<Cue>,
    context: SourceContext,
): List<Mention> {
    val date = dates[index]
    if (isDocumentDate(date)) return emptyList()
    val found =
        before.filter { reaches(it, date, context.words.advert) }.map { it to false } +
            after.filter { reachesBack(it, index) }.map { it to true }
    return found
        .filterNot { (cue, _) -> cue.kind in NOT_AT_A_START && isStartOrLimit(date, cue.range) }
        .groupBy { it.first.kind }
        .values
        .mapNotNull { cues -> cues.firstNotNullOfOrNull { (cue, follows) -> mention(date, cue, follows, context) } }
}

private fun DateLine.reaches(
    cue: Cue,
    date: WrittenDate,
    advert: Boolean,
): Boolean =
    cue.range.last < date.range.first &&
        (leadsTo(cue.range.last + 1, date.range.first, cue.kind) || namesStationOrTime(cue, date, advert)) &&
        cue.follows?.matchesAt(folded, date.range.last + 1) != false &&
        !(cue.amount && date.readings.any { it.year == null })

/** Whether the phrase after the date at [index] speaks of that date. */
private fun DateLine.reachesBack(
    cue: Cue,
    index: Int,
): Boolean {
    val date = dates[index]
    val next = dates.getOrNull(index + 1)
    return sameClause(date, cue.range) &&
        (next == null || next.range.first >= cue.range.first) &&
        dates.none { it.range.first > cue.range.last && leadsTo(cue.range.last + 1, it.range.first, cue.kind) } &&
        !isDatedFrom(date)
}

internal fun DateLine.mention(
    date: WrittenDate,
    cue: Cue,
    follows: Boolean,
    context: SourceContext,
): Mention? {
    val around = minOf(cue.range.first, date.range.first)..maxOf(cue.range.last, date.range.last)
    // "Votre réservation du 14 au 17" names its last day in full. A move goes "du 14 au 17" as well.
    val isTheLastDay = if (cue.kind == DateKind.Event) !cue.anew && endsAStay(date) else endsAStretch(date)
    val possible = if (isTheLastDay) null else possibleDays(date, context.arrived, cue.kind)
    val days = possible?.takeIf { !isAnExample(date) && allows(cue, date, sentenceText(around), context) }
    if (days == null) return null
    val time = if (cue.kind == DateKind.Event) timeOf(date, cue) else null
    val words = quote(cue.range, date.range, maxOf(time?.end ?: 0, date.range.last + 1), follows)
    val oneOfALoan = cue.kind == DateKind.Due && context.words.lends && EACH_BOOK.matches(folded.substring(cue.range))
    val instalment = cue.kind == DateKind.Due && INSTALMENT.containsMatchIn(folded)
    return Mention(cue.kind, days, time, words, cue.stay || oneOfALoan || instalment, cue.leaves, cue.anew)
}

private const val LONGEST_LINK = 10

/** "II rata", "2. Rate", "Instalment 2 of 3": one of several payments of one bill. */
private val INSTALMENT =
    wholeWords(
        listOf("(?:i{1,3}|iv|\\d(?:a|ª)?) rata", "rata (?:n\\.? ?)?\\d", "\\d\\. (?:teil)?rate", "rate \\d") +
            listOf("instal?lment \\d", "\\d(?:st|nd|rd|th) instal?lment") +
            listOf("(?:prima|seconda|terza|quarta|ultima) rata", "(?:first|second|third|final) instal?lment") +
            listOf("(?:erste|zweite|dritte|letzte) (?:teil)?rate", "(?:première|deuxième|troisième) échéance") +
            listOf("acompte \\d", "\\d(?:er|re|e|ème) (?:acompte|échéance|tranche)"),
    )

/** The labels a library prints beside each book. */
private val EACH_BOOK = wholeWords(listOf("due", "due date", "rückgabe bis", "rückgabedatum"))

private val NOT_AT_A_START = setOf(DateKind.Renewal, DateKind.TrialEnd)
private val BETWEEN_DATES = Regex("""(?:[ ,/&+|-]|(?:and|or|to|bis|und|oder|au|a|e|o|al) )*""")
