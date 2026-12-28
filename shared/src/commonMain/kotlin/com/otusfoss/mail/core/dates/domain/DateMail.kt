package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.domain.notificationSubject
import com.otusfoss.mail.core.text.MAX_LINE
import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.unwrapped
import kotlinx.datetime.LocalDate

/** A mail as the date finder reads it. */
class DateMail(
    subject: String,
    /** The sender's own words: each body part as text, without the mail it quotes. */
    texts: List<String>,
    /** The day it arrived, in the device's time zone. */
    val arrived: LocalDate,
    /** Whether a mailing list sent it. */
    val fromList: Boolean = false,
    /** Whether the caller already put wrapped paragraphs back together, knowing which text was wrapped. */
    joined: Boolean = false,
) {
    /** No longer than a line of a body, so that no phrase over and over in it is read for minutes. */
    val subject: String = subject.take(MAX_LINE)

    val texts: List<String> = if (joined) texts else texts.map { it.unwrapped() }

    /** The lines of each body, as far as the finder reads them, split once for all that reads them. */
    internal val bodies: List<List<DateLine>> by lazy {
        this.texts
            .partsRead()
            .map { dateLines(it).withoutFormerColumns() }
            .withoutSettledItems()
    }

    /** Each text as far as it is read, folded, to look for a word before reading any lines. */
    internal val foldedTexts: List<String> by lazy { this.texts.map { it.partRead().folded() } }
}

/** Raise it whenever the rules change, so mail on the device is read again. */
const val DATE_FINDER_VERSION = 3

/**
 * The dates [mail] states beside a phrase that says what they are for, soonest first, at most one
 * per kind. A wrong date is worse than none, so any doubt gives nothing. The subject of a reply or
 * a forward is not read. See docs/dates.md.
 */
fun findWrittenDates(mail: DateMail): List<MailDate> {
    val heading = headingLines(mail.subject)
    val nobodys = mail.fromList && !LIST_TOPIC.containsMatchIn(heading.title)
    return if (nobodys) emptyList() else datesUnder(heading, mail)
}

/** The dates [mail] states, with its subject read as [heading]. */
private fun datesUnder(
    heading: List<DateLine>,
    mail: DateMail,
): List<MailDate> {
    val title = heading.title
    // Bodies come first, so a date is quoted from a body when one states it.
    val sources = mail.bodies + listOf(heading)
    val lines = sources.flatten()
    val mentions = stated(sources, SourceContext(mail.arrived, title, renews = false, words = MailWords(lines)))
    // What follows only takes dates away, and it costs more than finding them.
    if (mentions.isEmpty()) return emptyList()
    val dueAhead = mentions.any { it.kind == DateKind.Due && it.days.any { day -> day > mail.arrived } }
    // A new day for a visit outweighs the words that called the old one off, unless it is cancelled in its turn.
    val newDays = mentions.filter { it.anew }.flatMapTo(mutableSetOf()) { it.days }
    val moved = newDays.isNotEmpty()
    val newTimes = mentions.filter { it.anew }.mapNotNullTo(mutableSetOf()) { it.time?.start }
    val again = if (moved) daysCancelledAgain(lines.said(), newDays, newTimes, mail.arrived) else emptyList()
    val advert = DateKind.Due.takeIf { isJobAdvert(title, lines) }
    val off = if (moved) null else saysOff(title, lines, mail.arrived)
    val ruledOut = ruledOut(title, lines, mail.fromList, dueAhead) + listOfNotNull(advert)
    val firstDay = mentions.filter { it.earliest && it.kind == DateKind.Event }.flatMap { it.days }.minOrNull()
    val standing =
        mentions.filterNot { it.kind in ruledOut || (it.kind == DateKind.Event && isGone(it, off, again, firstDay)) }
    val billed by lazy { billedMonth(mail.subject.folded(), lines.distinctSentences()) }
    return agreed(standing, mail.arrived).map { if (it.kind == DateKind.Due) it.copy(billed = billed) else it }
}

/**
 * Whether a visit is called off. A stay's check-out goes with its [firstDay]. After a move, [off] is
 * null and only the new day stands.
 */
private fun isGone(
    visit: Mention,
    off: Taken?,
    again: List<LocalDate>,
    firstDay: LocalDate?,
): Boolean {
    if (off == null) return !visit.anew || visit.days.any(again::contains)
    return off.takes(if (visit.endsAStay()) visit.days + listOfNotNull(firstDay) else visit.days)
}

private val A_LAST_DAY = Regex("""(?<![\p{L}])(?:check[- ]?out|abreise)(?![\p{L}])""")

/** What the phrases of each source say, and what the mail says as a whole when they name no visit. */
private fun stated(
    sources: List<List<DateLine>>,
    context: SourceContext,
): List<Mention> {
    val said =
        sources.flatMap { lines ->
            val renews =
                SUBSCRIPTION.containsMatchIn(context.subject) ||
                    lines.distinct().any { SUBSCRIPTION.containsMatchIn(it.folded) }
            mentions(lines, context.renewing(renews))
        }
    val all =
        if (said.any { it.kind == DateKind.Event }) {
            said.fromTheStaysFirstDay(sources.flatten(), context)
        } else {
            said + visitsOfTheMail(sources, context)
        }
    // The blocks are read for their times only when a visit still lacks one.
    if (all.none { it.kind == DateKind.Event && it.time == null }) return all
    val times = timesUnderDays(sources.flatten(), context)
    return all.map { it.timedBy(times) }
}

/** "Check-out: 10 March" under "your room from 3 to 10 March" repeats the stay's end, so it starts on the 3rd. */
private fun List<Mention>.fromTheStaysFirstDay(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    val (visits, others) = partition { it.kind == DateKind.Event }
    if (!visits.all { it.endsAStay() }) return this
    val stays = writtenStays(lines, context, visits.flatMapTo(mutableSetOf()) { it.days })
    return if (stays.isEmpty()) this else others + stays
}

private fun Mention.endsAStay(): Boolean = A_LAST_DAY.containsMatchIn(words.text.folded())

/** The visit the mail as a whole tells of, or else the new day it gives one. */
private fun visitsOfTheMail(
    sources: List<List<DateLine>>,
    context: SourceContext,
): List<Mention> = wholeMailDates(sources, context).ifEmpty { newDayMentions(sources.flatten(), context) }

/** The subject as the finder reads it; that of a reply or a forward reads as empty. */
internal fun headingLines(subject: String): List<DateLine> =
    dateLines(
        subject
            .notificationSubject(allowForwards = false)
            .orEmpty(),
    )

/** Phrase after phrase is checked against the subject, so only its start counts. */
internal val List<DateLine>.title: String get() = joinToString(" ") { it.folded }.take(MAX_TITLE)

/** Each body as far as the finder reads it, all of them together at most [MAX_BODIES] characters. */
private fun List<String>.partsRead(): List<String> {
    var left = MAX_BODIES
    return take(MAX_TEXTS).map { text -> text.partRead(left).also { left -= it.length } }
}

private const val MAX_TITLE = 500
private const val MAX_TEXTS = 8
private const val MAX_BODIES = 128_000
