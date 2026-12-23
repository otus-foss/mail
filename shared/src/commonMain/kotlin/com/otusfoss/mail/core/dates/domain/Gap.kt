package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/**
 * Whether what stands from [from] until [until] may stand between a phrase and its date: a colon, a
 * dash, an opening bracket, an amount of money, a time, and up to three small words. A date of [kind] takes
 * no word that turns it into an end date, such as "bis" before a renewal.
 */
internal fun DateLine.leadsTo(
    from: Int,
    until: Int,
    kind: DateKind,
): Boolean {
    if (until < from || until - from > LONGEST_GAP) return false
    val between = folded.substring(from, until)
    // Only for a renewal: "Amount due ... will be taken on" says the reader has nothing to do.
    val said = if (kind == DateKind.Renewal) TAKES_PLACE.replace(between, " ") else between
    val rest = ZONE_NOTE.replace(TIME.replace(MONEY.replace(said, " "), " "), " ")
    val words = GAP_WORD.findAll(rest).map { it.value }.toList()
    val allowed = if (kind == DateKind.Renewal) SMALL_WORDS - UNTIL_WORDS else SMALL_WORDS
    return words.size <= MOST_WORDS &&
        words.all { it in allowed } &&
        rest.all { it.isLetter() || it in MARKS }
}

private const val LONGEST_GAP = 60
private const val MOST_WORDS = 3
private const val MARKS = " :-('|*"

private val TAKES_PLACE =
    Regex("""(?<![\p{L}])(?:will be (?:taken|charged)|aura lieu|avra luogo|erfolgt)(?![\p{L}])""")

/** "Due date (UTC):". */
private val ZONE_NOTE = Regex("""\((?:utc|gmt|cet|cest|mez|mesz)\)""")

private const val SIGN = """(?:chf|sfr\.?|fr\.|eur|usd|gbp|€|\$|£)"""
private const val SIGN_AFTER = """(?:chf|eur|usd|gbp|€|\$|£|euros?|franken|francs?|pounds?|dollars?)"""
private const val NUMBER = """\d[\d'., ]{0,14}(?:[.,]-)?"""

/** An amount, also with the word before it: "renews for $99.00 on". */
internal val MONEY =
    foldedRegex("""(?:(?<![\p{L}])(?:for|für|um|pour) )?(?:$SIGN ?$NUMBER|$NUMBER ?$SIGN_AFTER(?![\p{L}]))""")

/** "due by 11:59 PM on", "reply by 5pm on". */
private val TIME =
    Regex(
        """(?<!\d)\d{1,2}(?:(?:[:.h]\d\d)? ?(?:am|pm|a\.m\.|p\.m\.|uhr|h|noon|midnight)(?![\p{L}])|[:h]\d\d)|""" +
            """(?<![\p{L}])(?:noon|midday|midnight|midi|minuit|mezzogiorno|mezzanotte)(?![\p{L}])""",
    )
private val GAP_WORD = Regex("""\p{L}+'?""")

private val SMALL_WORDS =
    setOf("on", "by", "the", "is", "are", "at", "of", "an", "or", "be") +
        setOf("am", "den", "dem", "der", "das", "die", "zum", "zur", "bis", "spatestens", "spaetestens", "ist") +
        setOf("per", "auf", "le", "la", "les", "l'", "il", "du", "de", "des", "au", "a", "est") +
        setOf("di", "del", "della", "al", "all'", "entro", "giorno", "e") +
        setOf("automatically", "automatisch", "automatiquement", "automaticamente")

/** After a renewal phrase these give the day it runs to, not the day it renews. */
private val UNTIL_WORDS = setOf("bis", "zum", "au", "al", "all'", "a")
