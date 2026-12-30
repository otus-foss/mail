package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex

/**
 * Whether what stands between a booking and its date is only small words, names after a preposition,
 * times and numbers of people, with a comma only beside a weekday or a time.
 */
internal fun isHarmlessMiddle(
    between: String,
    weekdayNext: Boolean,
    most: Int = MOST_WORDS,
): Boolean {
    val words = between.split(' ').filter { it.isNotEmpty() }
    return words.size <= most && commasPause(words, weekdayNext) && areKnown(words)
}

/** Whether each comma stands beside a weekday or a time; [weekdayNext] says the date opens with one. */
private fun commasPause(
    words: List<String>,
    weekdayNext: Boolean,
): Boolean =
    words.indices.all { index ->
        !words[index].endsWith(',') ||
            isWhen(words[index].plain()) ||
            (words.getOrNull(index + 1)?.let { isWhen(it.plain()) } ?: weekdayNext)
    }

private fun areKnown(words: List<String>): Boolean {
    var naming = false
    return words.indices.all { index ->
        val word = words[index].plain()
        val named = naming && (words[index].first().isUpperCase() || word in TITLES)
        val leads = word in NAME_LEADS || (naming && (word in ARTICLES || named))
        val kind = naming && word in KIND_WORDS
        val known = named || leads || kind || isSmall(word, words.getOrNull(index - 1))
        naming = leads || kind
        known
    }
}

private fun isSmall(
    word: String,
    before: String?,
): Boolean =
    word in MIDDLE_WORDS ||
        isWhen(word) ||
        (word in PEOPLE_WORDS && before?.all(Char::isDigit) == true) ||
        SETTLED_BEFORE_COLON.matches(word)

private fun String.plain(): String = trimEnd(',', '.', '!').folded()

/** Whether [word] is a weekday, a time or a part of one. */
private fun isWhen(word: String): Boolean = isWeekday(word) || CLOCK_WORD.matches(word)

private const val MOST_WORDS = 10

/** "La prenotazione è confermata: sabato" gives the day after its colon. */
private val SETTLED_BEFORE_COLON = foldedRegex("""(?:confirmed|booked|gebucht|bestätigt|confirmee?|confermat[oa]):""")

private val CLOCK_WORD =
    Regex("""\d{1,2}(?:[:.h]\d\d)?(?:am|pm|uhr|h)?|-|–|uhr|am|pm|h|a\.m|p\.m|o'clock|ore""")
