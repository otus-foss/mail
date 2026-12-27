package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wordsBefore

/** The word an hour is said with, as "uhr" or "pm", the [minutes] behind it, and the [end] of them all. */
internal data class SpokenHour(
    val unit: String,
    val minutes: String?,
    val end: Int,
)

/** How the clock that [clock] found on this line is said: "14 Uhr 30", "à 14 heures 30", "alle 8 e mezza". */
internal fun DateLine.spokenHour(clock: MatchResult): SpokenHour {
    val (mark, minute, said) = clock.groupValues.drop(2)
    val heures = if (mark.isEmpty() && said.isEmpty()) heuresAfter(clock) else null
    val unit = if (heures != null) "uhr" else unitOf(said)
    val from = (heures ?: clock).range.last + 1
    val behind = if (minute.isEmpty()) minutesAt(from, afterUhr = unit == "uhr") else null
    val minutes = behind?.groupValues?.get(1)?.let { MINUTES_OF_A_PART[it] ?: it }
    return SpokenHour(unit, minutes, end = behind?.let { it.range.last + 1 } ?: from)
}

/** Without the "à", "10 heures" is an amount of hours. */
private fun DateLine.heuresAfter(clock: MatchResult): MatchResult? =
    HEURES
        .matchAt(folded, clock.range.last + 1)
        ?.takeIf { A_BEFORE.containsMatchIn(folded.wordsBefore(clock.range.first, A_AND_SPACE)) }

private fun DateLine.minutesAt(
    at: Int,
    afterUhr: Boolean,
): MatchResult? = MINUTES_AFTER.takeIf { afterUhr }?.matchAt(folded, at) ?: PART_OF_AN_HOUR.matchAt(folded, at)

/** "4 o'clock in the afternoon" names its half of the day in words. */
private fun unitOf(said: String): String =
    when {
        !said.startsWith("o'clock") -> said
        said.endsWith("afternoon") || said.endsWith("evening") -> "pm"
        said.endsWith("morning") -> "am"
        else -> "uhr"
    }

/** Not the "12" of "um 10 Uhr 12 km von hier". */
private val MINUTES_AFTER = Regex(""" ([0-5]\d)(?![\d\p{L}]|[.:]\d| ?(?:km|kilometer|m|meter)(?![\p{L}]))""")

private val PART_OF_AN_HOUR = Regex(""" ?(?:e|et) (mezz[ao]|un quarto|tre quarti|demie|quart)(?![\p{L}])""")

private val MINUTES_OF_A_PART =
    mapOf("mezza" to "30", "mezzo" to "30", "demie" to "30") +
        mapOf("un quarto" to "15", "quart" to "15", "tre quarti" to "45")

private val A_BEFORE = Regex("""(?<![\p{L}])a $""")

/** Room for the "à", its space and the letter before it. */
private const val A_AND_SPACE = 3

/** Not "à 2 heures de Lyon", nor "à 48 heures avant". */
private val HEURES = Regex(""" heures?(?![\p{L}])(?! (?:(?:de|avant|apres|a l'avance)(?![\p{L}])|d'))""")
