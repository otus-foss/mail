package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.DayOfWeek

/**
 * [date] with the weekday written right before it, whose days narrow what the date can mean. A
 * short form that two languages use for different days, such as "Di", allows both. Nothing before
 * [notBefore] is its weekday.
 */
internal fun withWeekday(
    folded: String,
    date: WrittenDate,
    notBefore: Int,
): WrittenDate {
    val from = maxOf(notBefore, date.range.first - WINDOW)
    val match = WEEKDAY_BEFORE.find(folded.substring(from, date.range.first))
    val word = match?.groupValues?.get(1)
    val german = word !in ALSO_ENGLISH || DOTTED_DAY.matchesAt(folded, date.range.first)
    val days = word?.takeIf { german }?.let(WEEKDAYS::get)
    return if (days == null) date else date.copy(range = from + match.range.first..date.range.last, weekdays = days)
}

/** Each day's names in English, German, French and Italian, in full and shortened. */
private val NAMES =
    listOf(
        DayOfWeek.MONDAY to "monday montag lundi lunedi mon mo lun",
        DayOfWeek.TUESDAY to "tuesday dienstag mardi martedi tue tues di mar",
        DayOfWeek.WEDNESDAY to "wednesday mittwoch mercredi mercoledi wed mi mer",
        DayOfWeek.THURSDAY to "thursday donnerstag jeudi giovedi thu thur thurs do jeu gio",
        DayOfWeek.FRIDAY to "friday freitag vendredi venerdi fri fr ven",
        DayOfWeek.SATURDAY to "saturday samstag sonnabend samedi sabato sat sa sam sab",
        DayOfWeek.SUNDAY to "sunday sonntag dimanche domenica sun so di dim dom",
    )

private val WEEKDAYS: Map<String, Set<DayOfWeek>> =
    NAMES
        .flatMap { (day, names) -> names.split(' ').map { it to day } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.toSet() }

/** Whether [word] of folded text names a weekday, in full or shortened. */
internal fun isWeekday(word: String): Boolean = word in WEEKDAYS

private const val WINDOW = 20

/** "We'll do 22 January", "So 22 January": German writes its day with a dot, as in "Do, 22. Januar". */
private val ALSO_ENGLISH = setOf("do", "so")
private val DOTTED_DAY = Regex("""\d{1,2}\.""")

/** A word right before a date, perhaps with a dot, a comma and an article: "Freitag, den ". */
private val WEEKDAY_BEFORE = Regex("""(?<![\p{L}])(\p{L}{2,12})\.?,? ?(?:[·•|] ?)?(?:(?:den|dem|the|le|il) )?$""")
