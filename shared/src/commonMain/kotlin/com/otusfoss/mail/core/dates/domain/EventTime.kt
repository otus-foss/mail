package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wordsBefore
import kotlinx.datetime.LocalTime

/** When an event starts, how many [minutes] a range says it lasts, and where the time ends on its line. */
internal data class EventTime(
    val start: LocalTime,
    val minutes: Int?,
    val end: Int,
)

/**
 * The time right after the date that ends at [last] of this line, or null when it names none. After
 * a [labelled] place, such as "Departure:", "16.34" is a time with no word of time before it.
 */
internal fun DateLine.timeAfter(
    last: Int,
    labelled: Boolean = false,
): EventTime? {
    val lead = LEAD.textAt(folded, last + 1)
    val first = clockAt(last + 1 + lead.length) ?: return null
    val from = last + 1 + lead.length
    val between = BETWEEN.containsMatchIn(folded.wordsBefore(from, HEAD_BETWEEN))
    val joined = if (between) AND_RANGE.textAt(folded, first.end) else ""
    val link = joined.ifEmpty { RANGE.textAt(folded, first.end) }
    val second = if (link.isEmpty()) null else clockAt(first.end + link.length)
    val words = lead.split(' ', ',', '-', '(', '|')
    val worded = labelled || words.any { it in PREPOSITIONS }
    // "ore 9" and "h 9" name an hour, as "9 Uhr" does.
    val said = words.any { it in HOUR_LEADS } || (ITALIAN_HOUR in words && followsAnItalianDate(last))
    val hour = if (said) first.saidAsHour() else first
    val time = if (second == null) hour.alone(worded) else range(hour, second, worded)
    // "3 pm ET" is another clock than the reader's, so only the day is sure.
    return time?.takeUnless { ZONE.matchesAt(text, it.end) }
}

/** "sabato 20 novembre alle 13": in Italian no unit is owed. German "alle 13" counts heads. */
private fun DateLine.followsAnItalianDate(last: Int): Boolean =
    dates.any { it.range.last == last && ITALIAN_DATE.containsMatchIn(folded.substring(it.range)) }

/** A time as written: its [hour] and [minute], and the [form] and [half] of the day that tell it is one. */
private class Clock(
    val hour: Int,
    val minute: Int,
    val form: Char,
    val twoDigits: Boolean,
    val half: String,
    val end: Int,
) {
    /** The time of day, or null when the words could mean a number or either half of the day. */
    fun time(
        worded: Boolean,
        halfSaid: String = half,
        formSaid: Char = form,
    ): LocalTime? {
        val told =
            when (formSaid) {
                ':' -> halfSaid.isNotEmpty() || twoDigits || hour >= SURE_HOUR
                '.' -> halfSaid.isNotEmpty() || worded
                HOURS -> true
                else -> halfSaid.isNotEmpty()
            }
        val of24 =
            when (halfSaid) {
                "am", "a.m." -> (hour % HALF_DAY).takeIf { hour in 1..HALF_DAY }
                "pm", "p.m." -> (hour % HALF_DAY + HALF_DAY).takeIf { hour in 1..HALF_DAY }
                else -> hour
            }
        return of24?.takeIf { told }?.let { runCatching { LocalTime(it, minute) }.getOrNull() }
    }

    fun saidAsHour(): Clock = if (form == BARE) Clock(hour, minute, HOURS, twoDigits, half, end) else this

    fun alone(worded: Boolean): EventTime? = time(worded)?.let { EventTime(it, minutes = null, end = end) }
}

/** "14:30-15:30", "14-15 Uhr", "2-3 pm": the second time's unit counts for a first that has none. */
private fun range(
    first: Clock,
    second: Clock,
    worded: Boolean,
): EventTime? {
    val until = second.time(worded)
    // "10.30-11.15 Uhr": the unit behind the second time counts for both.
    val unsaid = first.form == BARE || (first.form == '.' && second.form == HOURS)
    val form = if (unsaid) second.form else first.form
    val start = first.time(worded, first.half.ifEmpty { second.half }, form)
    return if (until == null) first.alone(worded) else start?.let { lasting(it, until, second.end) }
}

private fun lasting(
    start: LocalTime,
    until: LocalTime,
    end: Int,
): EventTime? {
    val minutes = (until.toSecondOfDay() - start.toSecondOfDay()) / SECONDS
    return EventTime(start, minutes, end).takeIf { minutes > 0 }
}

private fun DateLine.clockAt(at: Int): Clock? {
    val match = CLOCK.matchAt(folded, at) ?: return null
    val (hour, mark, minute) = match.destructured
    val unit = unitOf(match.groupValues.last())
    val spoken = if (unit == "uhr" && minute.isEmpty()) MINUTES_AFTER.matchAt(folded, match.range.last + 1) else null
    val end = (spoken ?: match).range.last + 1
    // "12:00 am Bahnhof" is German for "at the station".
    val atThe = unit == "am" && text.getOrNull(end) == ' ' && text.getOrNull(end + 1)?.isUpperCase() == true
    val form =
        when {
            mark.trim() == "h" || unit == "uhr" -> HOURS
            minute.isEmpty() -> BARE
            else -> mark.single()
        }
    return Clock(
        hour = hour.toInt(),
        minute = (spoken?.groupValues?.get(1) ?: minute.ifEmpty { "0" }).toInt(),
        form = form,
        twoDigits = hour.length == 2,
        half = if (atThe || unit == "uhr") "" else unit,
        end = end,
    )
}

/** "4 o'clock in the afternoon" names its half of the day in words. */
private fun unitOf(said: String): String =
    when {
        !said.startsWith("o'clock") -> said
        said.endsWith("afternoon") || said.endsWith("evening") -> "pm"
        said.endsWith("morning") -> "am"
        else -> "uhr"
    }

/**
 * The clock times this line prints outside its dates, each read as [timeAfter] reads one: "20:00",
 * "8 pm", "20h", "20 Uhr". A number with a point needs a word of time beside it, and is no amount.
 */
internal fun DateLine.clockTimes(): List<LocalTime> =
    CLOCK
        .findAll(folded)
        .map { it.range.first }
        .filter { startsNumber(it) && dates.none { date -> it in date.range } }
        .mapNotNull(::timeAt)
        .toList()

private fun DateLine.startsNumber(at: Int): Boolean =
    folded.getOrNull(at - 1)?.let { it.isDigit() || it in NUMBER_MARKS } != true

private fun DateLine.timeAt(at: Int): LocalTime? {
    val clock = clockAt(at) ?: return null
    val head = folded.wordsBefore(at, HEAD)
    val amount = clock.form == '.' && (PRICE_BEFORE.containsMatchIn(head) || PRICE_AFTER.matchesAt(folded, clock.end))
    val word = head.trimEnd(' ', ':', ',', '-').takeLastWhile { it.isLetter() }
    return if (amount) null else clock.time(worded = word in PREPOSITIONS)
}

private fun Regex.textAt(
    text: String,
    at: Int,
): String = matchAt(text, at)?.value.orEmpty()

/** "14 Uhr 30". */
private val MINUTES_AFTER = Regex(""" ([0-5]\d)(?![\d\p{L}]|[.:]\d)""")

/** A named time zone, as senders write it. "Ortszeit" and "local time" are the reader's own. */
private val ZONE =
    Regex(
        """ ?\(?(?:(?:ET|EST|EDT|CT|CST|CDT|MT|MST|PT|PST|PDT|GMT|UTC|WET|WEZ|BST|CET|CEST|MEZ|MESZ|IST|JST)""" +
            """(?![\p{L}])|(?:Eastern|Central|Mountain|Pacific|UK|British|London|European)""" +
            """(?: Standard| Summer| Daylight)? [Tt]ime(?![\p{L}])|(?:Pacific|Eastern)(?![\p{L}]| \p{Lu}))""",
    )

private const val BARE = ' '
private const val HOURS = 'h'
private const val HALF_DAY = 12
private const val SURE_HOUR = 7
private const val SECONDS = 60
private const val NUMBER_MARKS = ":.,'"

private const val HEAD_BETWEEN = 20

/** How far before a clock its word of time or its currency stands. */
private const val HEAD = 8

private val PRICE_BEFORE = Regex("""(?:chf|eur|usd|gbp|fr\.|€|\$|£) ?$""")
private val PRICE_AFTER = Regex(""" ?(?:chf|eur|usd|gbp|fr\.|€|\$|£|%|euros?|franken)""")

private val HOUR_LEADS = setOf("ore", "h")
private const val ITALIAN_HOUR = "alle"
private val ITALIAN_DATE =
    Regex(
        """(?<![\p{L}])(?:lunedi|martedi|mercoledi|giovedi|venerdi|sabato|domenica|gennaio|febbraio|marzo|aprile|""" +
            """maggio|giugno|luglio|agosto|settembre|ottobre|dicembre)(?![\p{L}])""",
    )
private val PREPOSITIONS =
    setOf(
        "um",
        "at",
        "a",
        "alle",
        "ore",
        "h",
        "from",
        "von",
        "de",
        "dalle",
        "ab",
        "partir",
        "between",
        "zwischen",
        "entre",
        "tra",
        "around",
        "gegen",
        "vers",
        "verso",
    )
private val LEAD =
    Regex(
        """[ ,(|·•-]{0,4}""" +
            """(?:(?:um|at|a|alle|ore|h|from|von|de|dalle|ab|dep|dep\.|partir|between|zwischen|entre|tra|fra|le|""" +
            """around|gegen|vers|verso) ){0,3}""",
    )
private val RANGE = Regex(""" ?(?:-|(?:bis|to|alle|a|until)(?![\p{L}])) ?""")

/** After "between" and its kin, "and" joins the two ends of a range. */
private val BETWEEN = Regex("""(?<![\p{L}])(?:between|zwischen|entre|tra|fra) (?:le |les |le ore )?$""")
private val AND_RANGE = Regex(""" (?:and|und|et|e) (?:le |les |le ore )?""")
private val CLOCK =
    Regex(
        """(\d{1,2})(?:([:.]| ?h(?![\p{L}]) ?)(\d\d)?)?""" +
            """(?: ?(uhr|am|pm|a\.m\.|p\.m\.|o'clock(?: in the (?:afternoon|evening|morning))?)(?![\p{L}]))?""" +
            """(?![\d\p{L}])""",
    )
