package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.domain.notificationSubject
import kotlinx.datetime.LocalDate

/** A mail as the date finder reads it. */
class DateMail(
    val subject: String,
    /** The sender's own words: each body part as text, without the mail it quotes. */
    val texts: List<String>,
    /** The day it arrived, in the device's time zone. */
    val arrived: LocalDate,
    /** Whether a mailing list sent it. */
    val fromList: Boolean = false,
)

/** Raise it whenever the rules change, so mail on the device is read again. */
const val DATE_FINDER_VERSION = 1

/**
 * The dates [mail] states beside a phrase that says what they are for, soonest first, at most one
 * per kind. A wrong date is worse than none, so any doubt gives nothing. The subject of a reply or
 * a forward is not read. See docs/dates.md.
 */
fun findWrittenDates(mail: DateMail): List<MailDate> {
    val heading = headingLines(mail.subject)
    // Bodies come first, so a date is quoted from a body when one states it.
    val sources = mail.texts.partsRead().map(::dateLines) + listOf(heading)
    val title = heading.title
    val lines = sources.flatten()
    val mentions = stated(sources, SourceContext(mail.arrived, title, renews = false, words = MailWords(lines)))
    val dueAhead = mentions.any { it.kind == DateKind.Due && it.days.any { day -> day > mail.arrived } }
    // A new day for a visit outweighs the words that called the old one off.
    val moved = mentions.any { it.anew }
    val advert = DateKind.Due.takeIf { isJobAdvert(title, lines) }
    val off = DateKind.Event.takeIf { !moved && saysOff(title, lines) }
    val ruledOut = ruledOut(title, lines, mail.fromList, dueAhead) + listOfNotNull(advert, off)
    val standing = mentions.filterNot { it.kind in ruledOut || (moved && it.kind == DateKind.Event && !it.anew) }
    return agreed(standing, mail.arrived)
}

/** What the phrases of each source say, and the date of a show when none of them names a visit's. */
private fun stated(
    sources: List<List<DateLine>>,
    context: SourceContext,
): List<Mention> {
    val said =
        sources.flatMap { lines ->
            val renews =
                SUBSCRIPTION.containsMatchIn(context.subject) ||
                    lines.any { SUBSCRIPTION.containsMatchIn(it.folded) }
            mentions(lines, context.renewing(renews))
        }
    if (said.any { it.kind == DateKind.Event }) return said
    val ahead =
        sources
            .flatten()
            .flatMap { it.dates }
            .flatMap { possibleDays(it, context.arrived, DateKind.Event).orEmpty() }
            .filter { it > context.arrived }
            .toSet()
    return said + sources.flatMap { shownDates(it, context, ahead) }
}

/** The subject as the finder reads it; that of a reply or a forward reads as empty. */
internal fun headingLines(subject: String): List<DateLine> =
    dateLines(
        subject
            .partRead()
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
