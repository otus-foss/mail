package com.otusfoss.mail.core.text

/**
 * This text with each line break that wrapping made turned into a space, so a sentence it broke
 * reads in one piece. Width tells such a break from the writer's, not words. A wrapped text has
 * several lines close to one longest width, and there a break is the wrapping's when the first word
 * of the next line would not have fitted. Where it would have fitted, the writer ended the line:
 * a row, an address, a list or a heading.
 *
 * A line that ends in one space goes on, as `format=flowed` writes it, and so does a long line
 * whose sentence is visibly not over. A blank line, a bullet, a label, a table's cells, a quote and
 * a signature end a paragraph.
 *
 * Where markup laid the lines out, wrapping set none of them, so their widths say nothing and
 * [byWidth] is off.
 */
internal fun String.unwrapped(byWidth: Boolean = true): String {
    val lines = split('\n')
    val width = if (byWidth) wrapWidth(lines) else null
    var signed = false
    var paragraph = 0
    // A pair of lines that stands many times is judged once.
    val judgedOnce = mutableMapOf<Pair<String, String>, Boolean>()
    return buildString(length) {
        lines.forEachIndexed { index, line ->
            val before = lines.getOrNull(index - 1)
            signed = signed || line == SIGNATURE
            val joins =
                before != null && !signed && paragraph + line.length < MAX_PARAGRAPH &&
                    judgedOnce.getOrPut(before to line) { goesOn(before, line, width) }
            if (joins) {
                while (lastOrNull() == ' ') deleteAt(lastIndex)
                append(' ').append(line.trimStart())
                paragraph += line.length
            } else {
                if (before != null) append('\n')
                append(line)
                paragraph = line.length
            }
        }
    }
}

/**
 * The width [lines] were wrapped at, as far as they show it: the longest one that others come close
 * to. Null for a text that was not wrapped.
 */
private fun wrapWidth(lines: List<String>): Int? {
    val lengths = lines.map { it.trimEnd().length }
    val longest = lengths.maxOrNull() ?: return null
    // Lines a word short of a narrow width count towards it.
    val near = lengths.filter { it in NARROWEST - SLACK..WIDEST }.sortedDescending()

    /** Whether [others] lines beside the one at [index] end within [SLACK] of it. */
    fun shared(
        index: Int,
        others: Int,
    ) = near.getOrNull(index + others)?.let { it >= near[index] - SLACK } == true

    // Two lines are enough only when nothing runs past them, which would show that nothing wraps.
    return near.indices
        .firstOrNull { near[it] >= NARROWEST && (shared(it, 2) || (shared(it, 1) && near[it] == longest)) }
        ?.let(near::get)
}

/** Whether the break between [before] and [next] is the wrapping's. */
private fun goesOn(
    before: String,
    next: String,
    width: Int?,
): Boolean {
    val end = before.trimEnd()
    val start = next.trimStart()
    if (end.isEmpty() || start.isEmpty() || startsAParagraph(end, start)) return false
    // More than one space is left where a reader blanked out what stood there.
    val flowed = before.endsWith(' ') && !before.endsWith("  ")
    val wrapped = width != null && end.length in width / 2..width && end.length + 1 + firstWord(start) > width
    return flowed || wrapped || isNotOver(end, start)
}

/**
 * Whether the sentence on the long line [end] visibly goes on in [start], which needs no width: a
 * footer of another width, or a mail with one long line, shows none.
 */
private fun isNotOver(
    end: String,
    start: String,
): Boolean =
    end.length in NARROWEST..WIDEST &&
        (end.last().isLowerCase() || end.last() == ',') &&
        (
            start.first().isLowerCase() || isHungOver(end, start) ||
                (start.first().isDigit() && lowercaseWords(start) >= WORDS_GOING_ON)
        )

private fun lowercaseWords(line: String): Int = line.split(' ').count { it.firstOrNull()?.isLowerCase() == true }

private fun startsAParagraph(
    end: String,
    start: String,
): Boolean =
    BULLET.containsMatchIn(start) ||
        (LABEL.containsMatchIn(start) && !runsOn(end, start)) ||
        (end.last() in ENDINGS && NUMBERED.containsMatchIn(start)) ||
        hasCells(end) ||
        hasCells(start) ||
        end.startsWith('>') ||
        start.startsWith('>')

/** "could you send the" over "following by Monday:" is one sentence, though the colon makes a label of it. */
private fun runsOn(
    end: String,
    start: String,
): Boolean = end.last().isLowerCase() && start.first().isLowerCase()

private fun hasCells(line: String): Boolean = '\t' in line || COLUMNS.containsMatchIn(line.trim())

private fun firstWord(line: String): Int = line.indexOf(' ').takeIf { it >= 0 } ?: line.length

private const val NARROWEST = 50
private const val WIDEST = 100

/** How far short of the width a wrapped line may end, by the word that moved down. */
private const val SLACK = 10
private const val MAX_PARAGRAPH = 1_000
private const val ENDINGS = ".!?:"
private const val WORDS_GOING_ON = 2
private const val SIGNATURE = "-- "

private val BULLET = Regex("""^(?:[-*•·‣◦–—|]\s|o |[-=_*#~]{3})""")

/** "… reaches us by" over "Monday 1 February": the weekday was still to come. */
private fun isHungOver(
    end: String,
    start: String,
): Boolean = HANGING.containsMatchIn(end) && WEEKDAY_FIRST.containsMatchIn(start)

private val WEEKDAY_FIRST =
    Regex(
        """^(?:(?:Mon|Tues|Wednes|Thurs|Fri|Satur|Sun)day|Montag|Dienstag|Mittwoch|Donnerstag|Freitag|Samstag|""" +
            """Sonntag)(?![\p{L}])""",
    )

/** "by", "bis", "entro": no line of prose is ended on one of these on purpose. */
private val HANGING = Regex("""(?<![\p{L}])(?:by|on|until|before|bis|am|vor|avant|au|le|entro|il|the|den|dem)$""")

private val NUMBERED = Regex("""^\d{1,2}[.)] """)
private val LABEL = Regex("""^\p{L}[^:.!?]{0,30}:(?:\s|$)""")

/** Two spaces after a full stop are a typist's, anywhere else they set columns apart. */
private val COLUMNS = Regex("""[^\s.!?] {2,}\S""")
