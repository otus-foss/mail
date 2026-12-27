package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.math.abs

/*
 * A block of labels and values, as a booking or an appointment sets out its day and its time: "Date"
 * near "Start", in any order and with other rows between, one value per line, cells side by side, or
 * headings over rows. A receipt prints a date and a time too, so the mail must speak of a gathering.
 */

/** The visits, trips and shows whose day and time the blocks of [lines] set out. */
internal fun blockDates(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    if (lines.all { it.dates.isEmpty() }) return emptyList()
    return labelledDays(lines, context) +
        lines.indices.flatMap {
            tableDays(lines, it, context) + tripDay(lines, it, context) +
                departureDay(lines, it, context)
        }
}

private fun labelledDays(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    val journey = lines.tellOfAJourney(context)
    val hours = lines.indices.flatMap { lines.hoursAt(it, journey) } + lines.indices.mapNotNull(lines::timetableHour)
    val back = lines.wayBack()
    val days =
        lines.indices.flatMap { lines.daysAt(it) }.ifEmpty {
            // "Departure: 07.00" under a sentence that names the day.
            listOfNotNull(lines.onlyDay(context).takeIf { hours.any { it.rank == Rank.Start } })
        }
    return days.mapNotNull { day ->
        // "Sailing: Friday, 14:20" states its start, "Date: Friday, 14:20" only a time beside it.
        val beside = day.beside?.let { Hour(day.at, it, if (rank(day.said) == Rank.Start) Rank.Start else Rank.Beside) }
        val hour =
            (
                hours.filter { abs(it.at - day.at) <= REACH_LINES && (it.at < back) == (day.at < back) } +
                    listOfNotNull(beside)
            ).maxWithOrNull(compareBy<Hour> { it.rank }.thenBy { -abs(it.at - day.at) }.thenBy { it.at >= day.at })
                ?: return@mapNotNull null
        val block = minOf(day.at, hour.at)..maxOf(day.at, hour.at)
        // A time that only stands beside a date is a show's or a journey's.
        val time = hour.time.takeUnless { hour.rank == Rank.Arrival }
        val mention = lines.visit(day, time, block, context, showsOnly = hour.rank == Rank.Beside)
        // A receipt is dated the day it arrives, and names that day with no label or only beside its time.
        val receipt = hour.rank == Rank.Beside || day.said.isEmpty()
        mention
            ?.takeUnless { receipt && context.arrived in it.days }
            ?.let { if (back < lines.size || BlockWords.leaving.matches(day.said)) it.asDeparture() else it }
            ?.markedIfMovedTo(lines, day.at, context)
    }
}

/** Where the way back starts, under its own heading after the way out's, or else past the last line. */
private fun List<DateLine>.wayBack(): Int {
    val out = indexOfFirst { BlockWords.departing.matches(it.folded) }
    val back = indexOfFirst { BlockWords.homeward.matches(it.folded) }
    return back.takeIf { out in 0..<back } ?: size
}

/** A show's or a journey's words, or a label for setting off. There an arrival is not the start. */
private fun List<DateLine>.tellOfAJourney(context: SourceContext): Boolean =
    BlockWords.showOrTrip.containsMatchIn(context.subject) ||
        any {
            BlockWords.showOrTrip.containsMatchIn(it.folded) || BlockWords.departingLabel.containsMatchIn(it.folded)
        }

/**
 * The time a label puts right under a day, for each day so written. "Date", the day, "Heure",
 * "15h00" says when, also where another rule found the day and the rows name no gathering. So does
 * the line right below a day's line, a start's label or a clock alone, when the day has one such time.
 */
internal fun timesUnderDays(
    lines: List<DateLine>,
    context: SourceContext,
): Map<Set<LocalDate>, EventTime> = lines.timesBelow(context) + lines.labelledTimes(context)

private fun List<DateLine>.labelledTimes(context: SourceContext): Map<Set<LocalDate>, EventTime> {
    val lines = this
    val journey = tellOfAJourney(context)
    return lines.indices
        .flatMap { lines.daysAt(it) + lines.daysAt(it, BlockWords.departingLabel) }
        .mapNotNull { day ->
            val hour =
                (day.at + 1..minOf(day.at + 2, lines.lastIndex))
                    .flatMap { lines.hoursAt(it, journey) }
                    .firstOrNull { it.rank >= Rank.Time }
            possibleDays(day.date, context.arrived, DateKind.Event)?.let { days -> hour?.let { days to it.time } }
        }.toMap()
}

private fun List<DateLine>.timesBelow(context: SourceContext): Map<Set<LocalDate>, EventTime> =
    zipWithNext()
        .mapNotNull { (line, below) ->
            val date = line.dates.singleOrNull() ?: return@mapNotNull null
            val time = below.onlyTime() ?: below.namedStart() ?: return@mapNotNull null
            // A receipt prints the day it arrives over a clock, which makes no visit of it.
            possibleDays(date, context.arrived, DateKind.Event)
                ?.takeIf { context.arrived !in it }
                ?.let { it to time.value }
        }.groupBy({ it.first }, { it.second })
        .mapNotNull { (days, times) -> times.distinctBy { it.start }.singleOrNull()?.let { days to it } }
        .toMap()

/** Of the days a trip leaves on the earliest is the one, and its time is when to be there. */
internal fun Mention.asDeparture(): Mention =
    Mention(kind, days, time, words, earliest = true, leaves = true, anew = anew)

/**
 * The visit on [day] at [time], when the mail or the rows of the [block] speak of one. A [journey]
 * may stand beside its price.
 */
internal fun List<DateLine>.visit(
    day: Day,
    time: EventTime?,
    block: IntRange,
    context: SourceContext,
    showsOnly: Boolean = false,
    journey: Boolean = false,
): Mention? {
    val rows = (block.first - ROWS_AROUND..block.last + ROWS_AROUND).mapNotNull(::getOrNull)
    return outing(day, time, context)
        ?.takeIf { context.speaksOfAGathering(rows.joinToString(" ") { it.folded }, showsOnly, journey) }
}

/** An event on [day] at [time], quoted from its line, when the day can be one. */
internal fun List<DateLine>.outing(
    day: Day,
    time: EventTime?,
    context: SourceContext,
): Mention? {
    val days = possibleDays(day.date, context.arrived, DateKind.Event) ?: return null
    val words = get(day.at).quote(day.label, day.date.range, day.date.range.last + 1, follows = false)
    return Mention(DateKind.Event, days, time, words)
}

/**
 * The subject, the first lines or the rows name a visit, a trip or a show, and none of them speaks of
 * goods, a payment, a sign-in or a survey. An order or a sum is no visit's, but a ticket has both.
 * A mail that asks its reader to sign up shows what they have not booked.
 */
private fun SourceContext.speaksOfAGathering(
    rows: String,
    showsOnly: Boolean,
    journey: Boolean,
): Boolean {
    val said = "$subject ${words.opening} $rows"
    return when {
        words.advert ||
            listOf(subject, rows).any(BlockWords.anotherMatter::containsMatchIn) ||
            BlockWords.alertOpening.containsMatchIn(words.opening) -> {
            false
        }

        BlockWords.showOrTrip.containsMatchIn(said) -> {
            true
        }

        else -> {
            !showsOnly && BlockWords.visit.containsMatchIn(said) &&
                (journey || isJourney(rows) || !BlockWords.orderOrSum.containsMatchIn(said))
        }
    }
}

private fun isJourney(rows: String): Boolean =
    BlockWords.leavesAt.containsMatchIn(rows) && BlockWords.arrivesAt.containsMatchIn(rows)

private const val REACH_LINES = 6
private const val ROWS_AROUND = 2
