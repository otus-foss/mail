package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.text.plainCharacters

/**
 * [text] between a left-to-right isolate and its end (Unicode UAX 9), so a right-to-left line does
 * not put its groups in the other order, as "482 913" would read "913 482".
 */
internal fun leftToRight(text: String): String = "$LEFT_TO_RIGHT_ISOLATE$text$POP_DIRECTIONAL_ISOLATE"

/**
 * [text], a sender's own words, with each place it writes [code] between those marks, so a
 * right-to-left line keeps a code written in groups in its order. Without a code, [text] as it is.
 */
fun withCodeLeftToRight(
    text: String,
    code: String?,
): String = withEachPlace(text, code) { written, _ -> leftToRight(written) }

/**
 * [text] with a dot for each letter or digit of [code] in each place that writes it, for words that
 * show while the device is locked. The spaces and dashes of a code written in groups go too.
 */
fun withCodeHidden(
    text: String,
    code: String?,
): String = withEachPlace(text, code) { _, characters -> HIDDEN.repeat(characters) }

/** [text] with [write] in each place that writes [code], given those words and the code's length. */
private fun withEachPlace(
    text: String,
    code: String?,
    write: (String, Int) -> String,
): String {
    val characters = code.orEmpty().filter { it.isLetterOrDigit() }
    if (characters.isEmpty()) return text
    // Read as the finder reads it, or a code it found with a narrow space or other digits is missed.
    val read = text.plainCharacters()
    // A space or a dash may part any two characters, as senders write "482 913" for 482913.
    val written = characters.toList().joinToString("[ -]?")
    val places =
        Regex("(?<![\\p{L}\\p{N}])$written(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
            .findAll(read.map { it.value }.joinToString(""))
            .map { read[it.range.first].index..read[it.range.last].index }
    // In one pass: copying the text again for each place takes a hostile subject minutes.
    return buildString {
        val rest =
            places.fold(0) { from, place ->
                appendRange(text, from, place.first)
                append(write(text.substring(place), characters.length))
                place.last + 1
            }
        appendRange(text, rest, text.length)
    }
}

private const val HIDDEN = "•"
private const val LEFT_TO_RIGHT_ISOLATE = '\u2066'
private const val POP_DIRECTIONAL_ISOLATE = '\u2069'
