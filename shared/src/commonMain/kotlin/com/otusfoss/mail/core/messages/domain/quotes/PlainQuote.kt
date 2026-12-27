package com.otusfoss.mail.core.messages.domain.quotes

/**
 * A plain-text reply split for the Read view's quote fold: the [body] the sender wrote, the
 * [header] above the quote when it names who wrote it, and the [quoted] text without its `>` marks.
 */
data class PlainQuote(
    val body: String,
    val header: QuoteHeader?,
    val quoted: String,
)

/**
 * [text] split where it starts quoting an earlier message: at an attribution line such as
 * "On … wrote:", also wrapped over two lines, an "-----Original Message-----" line, or `>` lines
 * that run to the end. An attribution line counts only over `>` lines that run to the end, or over plain
 * text when it names an address or a date.
 * Null when it quotes nothing, when `>` lines are mixed with replies, or when nothing comes before
 * the quote, so the message is never hidden.
 */
fun splitPlainQuote(text: String): PlainQuote? = splitQuote(text, nested = false)

/** One level of a quote: its [header], when it names who wrote it, and only its own [text]. */
data class QuoteLevelText(
    val header: QuoteHeader?,
    val text: String,
)

/**
 * This quote and the quotes nested in it, outermost first, up to [MAX_LEVELS], each with only its
 * own text and without its `>` marks. A level quoted in a way the split cannot read stays part of
 * the text of the level around it.
 */
fun PlainQuote.levels(): List<QuoteLevelText> {
    val quotes = generateSequence(this) { splitQuote(it.quoted, nested = true) }.take(MAX_LEVELS).toList()
    return quotes.mapIndexed { index, quote ->
        QuoteLevelText(quote.header, quotes.getOrNull(index + 1)?.body ?: quote.quoted)
    }
}

/**
 * A quote's [text] under its [header], as the levels it holds, outermost first, such as the text
 * of an HTML quote that quotes earlier mail as plain `>` lines or "On … wrote:" lines.
 */
fun quoteLevels(
    header: QuoteHeader?,
    text: String,
): List<QuoteLevelText> = PlainQuote("", header, text).levels()

/** [text] split at its quote; a [nested] quote may start at its first line, with nothing before it. */
private fun splitQuote(
    text: String,
    nested: Boolean,
): PlainQuote? {
    val lines = text.lines()
    val marks = QuoteMarks(lines)
    val start = lines.indices.firstNotNullOfOrNull { lines.quoteAt(it, marks) } ?: return null
    val body = lines.take(start.index).joinToString("\n").trimEnd()
    val quoted =
        lines
            .drop(start.contentFrom)
            .map { it.replaceFirst(MARK, "") }
            .dropWhile(String::isBlank)
            .joinToString("\n")
            .trimEnd()
    return PlainQuote(body, start.header, quoted).takeIf { (nested || body.isNotBlank()) && quoted.isNotBlank() }
}

/** Where a quote starts: its first line, its [header], and the line its text starts on. */
private class QuoteStart(
    val index: Int,
    val header: QuoteHeader?,
    val contentFrom: Int,
)

/** Where the `>` lines of a text stand, read once so that judging a line costs nothing more. */
private class QuoteMarks(
    lines: List<String>,
) {
    /** From this line on, every line is a `>` line or blank. */
    val onlyFrom = markedFrom(lines)
    private val last = lines.indexOfLast { it.isMarked() }

    // A signature or a mailing list's footer under the last `>` line is no reply to it.
    private val onlyAboveFooter =
        (last + 1 until lines.size)
            .firstOrNull { last >= 0 && FOOTER.matches(lines[it].trim()) }
            ?.let { markedFrom(lines.subList(0, it)) }
            ?: onlyFrom

    /** The quote under the [attribution] at line [index]; null when the lines there are not what it announces. */
    fun quoteUnder(
        index: Int,
        attribution: Pair<QuoteHeader, Int>,
    ): QuoteStart? {
        val (header, count) = attribution
        val from = index + count
        val announced = from >= onlyAboveFooter || (from > last && header.namesMessage)
        return QuoteStart(index, header, from).takeIf { announced }
    }

    private fun markedFrom(lines: List<String>): Int = lines.indexOfLast { !isMarkedOrBlank(it) } + 1
}

/** The quote starting at line [index]; [marks] says which lines an attribution or `>` line may quote. */
private fun List<String>.quoteAt(
    index: Int,
    marks: QuoteMarks,
): QuoteStart? {
    val line = this[index].trim()
    val attribution = attributionAt(index)
    return when {
        line.isEmpty() -> null
        attribution != null -> marks.quoteUnder(index, attribution)
        ORIGINAL.matches(line) -> originalAt(index, marks)
        line.startsWith('>') && index >= marks.onlyFrom -> QuoteStart(index, null, index)
        else -> null
    }
}

/**
 * An Outlook quote: the separator, then header fields up to the first other line. Without fields,
 * an "On … wrote:" line right after it names the quote instead, as Proton Mail writes it. A run of
 * separators counts as one, read in a loop since reading each in turn would overflow the stack.
 */
private fun List<String>.originalAt(
    index: Int,
    marks: QuoteMarks,
): QuoteStart {
    val last =
        generateSequence(index) { from -> nextNonBlank(from)?.takeIf { ORIGINAL.matches(this[it].trim()) } }.last()
    val fields = drop(last + 1).takeWhile(::isHeaderField)
    val attribution =
        nextNonBlank(last)
            ?.takeIf { fields.isEmpty() }
            ?.let { quoteAt(it, marks) }
            ?.takeIf { it.header != null }
    return attribution?.let { QuoteStart(index, it.header, it.contentFrom) }
        ?: QuoteStart(index, fieldsHeader(fields), last + 1 + fields.size)
}

internal fun List<String>.nextNonBlank(index: Int): Int? = (index + 1 until size).firstOrNull { this[it].isNotBlank() }

internal fun String.isMarked(): Boolean = trimStart().startsWith('>')

private fun isMarkedOrBlank(line: String): Boolean = line.isBlank() || line.isMarked()

private val MARK = Regex("""^\s?>\s?""")

/** The line a signature or a mailing list's footer starts with. */
private val FOOTER = Regex("--|_{10,}")
internal val ORIGINAL = Regex("^$ORIGINAL_MESSAGE$", RegexOption.IGNORE_CASE)

/** The separator line Outlook and Proton Mail write above a quoted message, in the four languages. */
internal const val ORIGINAL_MESSAGE =
    """-{2,}\s*(?:Original Message|Ursprüngliche Nachricht|Message d['’]origine|Messaggio originale)\s*-{2,}"""

/** How many quote levels a reply shows apart; deeper ones stay in the text of the last. */
private const val MAX_LEVELS = 8
