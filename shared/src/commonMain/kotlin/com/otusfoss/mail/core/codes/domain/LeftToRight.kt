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
): String {
    val characters = code.orEmpty().filter { it.isLetterOrDigit() }
    if (characters.isEmpty()) return text
    // Read as the finder reads it, or a code it found with a narrow space or other digits is missed.
    val read = text.plainCharacters()
    // A space or a dash may part any two characters, as senders write "482 913" for 482913.
    val written = characters.toList().joinToString("[ -]?")
    return Regex("(?<![\\p{L}\\p{N}])$written(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
        .findAll(read.map { it.value }.joinToString(""))
        .map { read[it.range.first].index..read[it.range.last].index }
        .toList()
        .foldRight(text) { place, marked -> marked.replaceRange(place, leftToRight(marked.substring(place))) }
}

private const val LEFT_TO_RIGHT_ISOLATE = '\u2066'
private const val POP_DIRECTIONAL_ISOLATE = '\u2069'
