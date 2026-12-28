package com.otusfoss.mail.core.messages.domain.quotes

/**
 * A text's [text] without what it quotes: [headed] when the header of a quote ended it, and
 * [marked] when it held `>` lines.
 */
internal class OwnText(
    val text: String,
    val headed: Boolean,
    val marked: Boolean,
)

/**
 * [text] up to the first quote header, also when nothing stands above it, and without its `>`
 * lines. A header is an attribution line such as "On … wrote:" that unmarked text follows, an
 * "Original Message" line, or the fields Outlook writes. An attribution over `>` lines only goes
 * with them, so answers written between those stay.
 */
internal fun ownText(text: String): OwnText {
    val lines = text.lines()
    val header = lines.indices.firstOrNull(lines::endsOwnText)
    val above = lines.take(header ?: lines.size)
    val attributions = above.indices.flatMap { it until it + above.attributionLines(it) }.toSet()
    val own = above.filterIndexed { index, line -> index !in attributions && !line.isMarked() }
    return OwnText(own.joinToString("\n"), headed = header != null, marked = above.any { it.isMarked() })
}

private fun List<String>.endsOwnText(index: Int): Boolean {
    val attribution = attributionLines(index)
    val line = this[index].trim()
    return ORIGINAL.matches(line) ||
        (line.startsWith('-') && getOrNull(index + 1)?.let { ORIGINAL.matches("$line ${it.trim()}") } == true) ||
        opensQuoteHeader((index until size).asSequence().map(::get)) ||
        (attribution > 0 && nextNonBlank(index + attribution - 1)?.let { this[it].isMarked() } != true)
}

/**
 * How many lines the attribution at [index] takes, 0 when none. A line without an address or a date counts
 * only over `>` lines, or it would end the text at a sentence of it.
 */
private fun List<String>.attributionLines(index: Int): Int {
    val (header, count) = attributionAt(index) ?: return 0
    val overMarks = nextNonBlank(index + count - 1)?.let { this[it].isMarked() } == true
    return if (overMarks || header.namesMessage) count else 0
}
