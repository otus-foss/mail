package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalTime

/** When an event starts, how many [minutes] a range says it lasts, and where the time ends on its line. */
internal data class EventTime(
    val start: LocalTime,
    val minutes: Int?,
    val end: Int,
)

/** The time right after the date that ends at [last] of this line, or null when it names none. */
internal fun DateLine.timeAfter(last: Int): EventTime? {
    val lead = LEAD.textAt(folded, last + 1)
    val first = clockAt(last + 1 + lead.length) ?: return null
    val link = RANGE.textAt(folded, first.end)
    val second = if (link.isEmpty()) null else clockAt(first.end + link.length)
    val worded = lead.split(' ', ',', '-').any { it in PREPOSITIONS }
    return if (second == null) first.alone(worded) else range(first, second, worded)
}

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

    fun alone(worded: Boolean): EventTime? = time(worded)?.let { EventTime(it, minutes = null, end = end) }
}

/** "14:30-15:30", "14-15 Uhr", "2-3 pm": the second time's unit counts for a first that has none. */
private fun range(
    first: Clock,
    second: Clock,
    worded: Boolean,
): EventTime? {
    val until = second.time(worded)
    val form = if (first.form == BARE) second.form else first.form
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
    val unit = match.groupValues.last()
    val end = match.range.last + 1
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
        minute = minute.ifEmpty { "0" }.toInt(),
        form = form,
        twoDigits = hour.length == 2,
        half = if (atThe || unit == "uhr") "" else unit,
        end = end,
    )
}

private fun Regex.textAt(
    text: String,
    at: Int,
): String = matchAt(text, at)?.value.orEmpty()

private const val BARE = ' '
private const val HOURS = 'h'
private const val HALF_DAY = 12
private const val SURE_HOUR = 7
private const val SECONDS = 60

private val PREPOSITIONS = setOf("um", "at", "a", "alle", "ore", "from", "von", "de", "dalle", "ab")
private val LEAD = Regex("""[ ,-]{0,3}(?:(?:um|at|a|alle|ore|from|von|de|dalle|ab) ){0,2}""")
private val RANGE = Regex(""" ?(?:-|bis|to|alle|a|until) ?""")
private val CLOCK =
    Regex(
        """(\d{1,2})(?:([:.]| ?h(?![\p{L}]) ?)(\d\d)?)?""" +
            """(?: ?(uhr|am|pm|a\.m\.|p\.m\.)(?![\p{L}]))?(?![\d\p{L}])""",
    )
