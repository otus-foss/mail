package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded

/** What a [DateJudge] takes a day for, and how sure it is of it, from 0 to 1. */
class Judgement(
    val kind: DateKind,
    val sureness: Float,
)

/**
 * Says what the days in a mail are for when the finder does not know its words. It only judges days
 * the finder has read, so it cannot name one the mail does not have.
 */
interface DateJudge {
    /** Tells the answers of one judge from another's, so that a mail is judged again by a new one. */
    val version: Int

    /** What each [DAY_AHEAD] in [text] is for, in their order; null for one it gives nothing for. */
    fun judge(text: String): List<Judgement?>
}

/** A day of a mail with what a judge took it for. */
private class JudgedDay(
    val day: MarkedDay,
    val kind: DateKind,
)

/** The dates this judge finds in the [passages] of [mail], soonest first, at most one per kind. */
internal fun DateJudge.datesIn(
    mail: DateMail,
    passages: List<Passage>,
): List<MailDate> {
    // A day that the mail leaves open is none, however sure the judge is of it.
    val open = leftOpen(mail.sentences())
    return passages
        .flatMap(::judged)
        .filterNot { it.kind in open }
        .groupBy { it.kind }
        .map { (_, days) -> days.first().kind.let { kind -> days.map { it.day }.soonest().asDate(kind, mail) } }
        .soonestFirst()
}

/** The [passage]'s own days that are for something. Its text can also hold the marks of days of other passages. */
private fun DateJudge.judged(passage: Passage): List<JudgedDay> {
    val marks = passage.text.indices.filter { passage.text[it] == DAY_AHEAD }
    val answers = marks.zip(judge(passage.text)).toMap()
    return passage.days.mapNotNull { day -> answers[day.place]?.let { JudgedDay(day, it.kind) } }
}

/** The earliest of these days, from the line that also tells its time when one does. */
private fun List<MarkedDay>.soonest(): MarkedDay = minWith(compareBy<MarkedDay> { it.day }.thenBy { it.time() == null })

private fun MarkedDay.time(): VisitTime? =
    line.timeBeside(date, line.sentence(date.range))
        ?: line.timeAfter(date.range.last, labelled = true)?.let { VisitTime(it, date.range.last + 1) }

private fun MarkedDay.asDate(
    kind: DateKind,
    mail: DateMail,
): MailDate {
    val time = if (kind == DateKind.Event) time()?.value else null
    val billed = if (kind == DateKind.Due) billedMonth(mail.subject.folded(), mail.sentences()) else null
    return MailDate(kind, day, time?.start, minutes = time?.minutes, source = quote(time), billed = billed)
}

private fun DateMail.sentences(): List<String> = (bodies.flatten() + headingLines(subject)).distinctSentences()

/** The words before the day in its sentence, as far as they fit, up to the day and its [time] behind it. */
private fun MarkedDay.quote(time: EventTime?): DateSource.Words {
    val sentence = line.sentence(date.range).first
    val from = maxOf(sentence, date.range.first - WORDS_BEFORE)
    val cut =
        if (from ==
            sentence
        ) {
            from
        } else {
            line.text.indexOf(' ', from).takeIf { it in from..date.range.first } ?: from
        }
    val start = (cut..date.range.first).first { !line.text[it].isWhitespace() }
    val end = maxOf(date.range.last + 1, time?.end ?: 0)
    return line.quote(start..date.range.first, date.range, end, follows = false)
}

private const val WORDS_BEFORE = 60
