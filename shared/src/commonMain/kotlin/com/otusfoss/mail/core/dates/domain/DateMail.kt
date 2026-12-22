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
    val mentions =
        sources.flatMap { lines ->
            val renews = SUBSCRIPTION.containsMatchIn(title) || lines.any { SUBSCRIPTION.containsMatchIn(it.folded) }
            mentions(lines, SourceContext(mail.arrived, title, renews))
        }
    val dueAhead = mentions.any { it.kind == DateKind.Due && it.days.any { day -> day > mail.arrived } }
    val advert = DateKind.Due.takeIf { isJobAdvert(title, sources.flatten()) }
    val ruledOut = ruledOut(title, sources.flatten(), mail.fromList, dueAhead) + listOfNotNull(advert)
    return agreed(mentions.filterNot { it.kind in ruledOut }, mail.arrived)
}

/**
 * Whether a mailing list's mail with [subject] is worth reading: its words count only under a subject
 * that speaks of a bill or a plan, and a ticket shop's booking data comes under one about a booking.
 */
fun listSubjectMayGiveDates(subject: String): Boolean =
    headingLines(subject).title.let { LIST_TOPIC.containsMatchIn(it) || BOOKED_TOPIC.containsMatchIn(it) }

/** The subject as the finder reads it; that of a reply or a forward reads as empty. */
private fun headingLines(subject: String): List<DateLine> =
    dateLines(
        subject
            .partRead()
            .notificationSubject(allowForwards = false)
            .orEmpty(),
    )

/** Phrase after phrase is checked against the subject, so only its start counts. */
private val List<DateLine>.title: String get() = joinToString(" ") { it.folded }.take(MAX_TITLE)

/** Each body as far as the finder reads it, all of them together at most [MAX_BODIES] characters. */
private fun List<String>.partsRead(): List<String> {
    var left = MAX_BODIES
    return take(MAX_TEXTS).map { text -> text.partRead(left).also { left -= it.length } }
}

private const val MAX_TITLE = 500
private const val MAX_TEXTS = 8
private const val MAX_BODIES = 128_000
