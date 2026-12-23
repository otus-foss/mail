package com.otusfoss.mail.core.dates.domain

/** The [minutes] said behind an hour, and the [end] of their words in the line. */
internal class SpokenMinutes(
    val minutes: String,
    val end: Int,
)

/** The minutes said at [at], right behind an hour: "14 Uhr 30", "alle 8 e mezza", "18h et demie". */
internal fun DateLine.spokenMinutes(
    at: Int,
    afterUhr: Boolean,
): SpokenMinutes? {
    val number = if (afterUhr) MINUTES_AFTER.matchAt(folded, at) else null
    val match = number ?: PART_OF_AN_HOUR.matchAt(folded, at) ?: return null
    val said = match.groupValues[1]
    return SpokenMinutes(MINUTES_OF_A_PART[said] ?: said, match.range.last + 1)
}

private val MINUTES_AFTER = Regex(""" ([0-5]\d)(?![\d\p{L}]|[.:]\d)""")

private val PART_OF_AN_HOUR = Regex(""" ?(?:e|et) (mezz[ao]|un quarto|tre quarti|demie|quart)(?![\p{L}])""")

private val MINUTES_OF_A_PART =
    mapOf("mezza" to "30", "mezzo" to "30", "demie" to "30") +
        mapOf("un quarto" to "15", "quart" to "15", "tre quarti" to "45")
