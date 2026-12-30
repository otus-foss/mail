package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.DayOfWeek

/*
 * A day of the month named by its weekday, with no month: "Friday the 29th", "Freitag, den 29.",
 * "vendredi 29 à 18h". It is the next such day of a month, and counts only when the weekday fits.
 */

/** The dates of [folded] that a weekday and the number of a day name. */
internal fun weekdayDates(folded: String): List<WrittenDate> =
    FORMS.flatMap { form ->
        form.findAll(folded).mapNotNull { match ->
            val (name, day) = match.destructured
            val month = NEXT_WORD.matchAt(folded, match.range.last + 1)?.groupValues?.get(1)
            writtenDate(match.range, listOf(Reading(null, null, day.toInt())))
                ?.takeUnless { month != null && isMonth(month) }
                ?.copy(weekdays = setOfNotNull(DAYS[name]))
        }
    }

private val DAYS: Map<String, DayOfWeek> =
    listOf(
        "monday montag lundi lunedi",
        "tuesday dienstag mardi martedi",
        "wednesday mittwoch mercredi mercoledi",
        "thursday donnerstag jeudi giovedi",
        "friday freitag vendredi venerdi",
        "saturday samstag samedi sabato",
        "sunday sonntag dimanche domenica",
    ).zip(DayOfWeek.entries)
        .flatMap { (names, day) -> names.split(' ').map { it to day } }
        .toMap()

private const val DAY = """(\d{1,2})"""

private const val ENGLISH = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
private const val GERMAN = "montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag"
private const val ROMANCE =
    "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|" +
        "lunedi|martedi|mercoledi|giovedi|venerdi|sabato|domenica"

/** Every weekday as folded text writes it. */
internal const val WEEKDAY_WORDS = "$ENGLISH|$GERMAN|$ROMANCE"

/** English says "the 29th", German "den 29.", French and Italian the number before an hour or an end. */
private val FORMS =
    listOf(
        Regex("""(?<![\p{L}])($ENGLISH),? (?:the )?$DAY(?:st|nd|rd|th)(?![\p{L}\d])"""),
        Regex("""(?<![\p{L}])($GERMAN),? (?:den|dem|der) $DAY\.(?! ?\d)"""),
        Regex(
            """(?<![\p{L}])($ROMANCE) $DAY(?:er)?""" +
                // What may follow tells it from a count, as in "lundi 15 personnes".
                """(?= ?[!?;]|[,)]|\.(?! ?\d)|$|,? (?:a|alle|des|dalle|vers|verso) \d|""" +
                """ (?:pour(?! cent)|per(?! cento)|ad|avec|con|chez|si|se) )""",
        ),
    )

private val NEXT_WORD = Regex(""" ?(?:of |de |d')?(\p{L}{3,12})""")
