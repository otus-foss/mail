package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.text.plainLines

/**
 * A token that looks like a code: its [value] to type and where it stands on its line. A
 * [reference] has letters as a booking's reference can, such as "ABC123", so a word about a booking
 * or a confirmation does not name it. A code of capitals alone counts only on a line of its own
 * ([ownLine]), since "Use code SUMMER" is a promotion.
 */
internal class Candidate(
    val value: String,
    val range: IntRange,
    val reference: Boolean = false,
) {
    val ownLine: Boolean get() = value.all { it in 'A'..'Z' }
}

/**
 * One non-empty line of a message, with its [words] and the [candidates] that look like codes. Both
 * are read when first asked for, since most mail names no code and needs no candidates.
 */
internal class CodeLine(
    val text: String,
) {
    val words: List<Word> by lazy(LazyThreadSafetyMode.NONE) { words(text) }
    val candidates: List<Candidate> by lazy(LazyThreadSafetyMode.NONE) { candidates(text) }
}

/** The non-empty lines of [text], its first [MAX_CHARS] characters, as [plainLines] reads them. */
internal fun codeLines(text: String): List<CodeLine> = text.plainLines(MAX_CHARS).map(::CodeLine)

/**
 * Whether [code] stands beside a word on its line that names it, a few words before or after it in
 * the same sentence with no other kind of number named between, or just after a word asking to
 * type it. A reference needs a word that names a code; "Enter ABC123" can be a booking.
 */
internal fun CodeLine.besideLabel(code: Candidate): Boolean =
    !code.ownLine && words.any { word -> namesBeside(word, code) || asksBefore(word, code) }

/** Whether [word] names [code] from before it or after it on this line. */
private fun CodeLine.namesBeside(
    word: Word,
    code: Candidate,
): Boolean =
    when {
        !word.namesCandidate(code) -> false
        word.range.last < code.range.first -> clearBetween(word.range.last + 1, code.range.first, LABEL_GAP)
        code.range.last < word.range.first -> clearBetween(code.range.last + 1, word.range.first, LABEL_AFTER_GAP)
        else -> false
    }

/** Whether [word] asks to type [code] just before it: "Enter 482913". */
private fun CodeLine.asksBefore(
    word: Word,
    code: Candidate,
): Boolean =
    word.command &&
        !code.reference &&
        word.range.last < code.range.first &&
        clearBetween(word.range.last + 1, code.range.first, COMMAND_GAP)

private fun Word.namesCandidate(code: Candidate): Boolean = if (code.reference) namesLetterCode else names

/**
 * Whether [code] stands alone on the line at [index], with the nearer of the two lines above naming
 * it, or the line below when neither names it or another kind of number, as a code set in large type
 * under "Verification code" comes out.
 */
internal fun List<CodeLine>.aloneUnderLabel(
    index: Int,
    code: Candidate,
): Boolean {
    val line = this[index]
    if (line.text.trim { it in FRAMES } != line.text.substring(code.range)) return false
    val above = listOfNotNull(getOrNull(index - 1), getOrNull(index - 2)).firstNotNullOfOrNull { it.labels(code) }
    return above ?: (getOrNull(index + 1)?.labels(code) == true)
}

/**
 * True when this line names [code], even beside words such as "card" or "phone" that sign-in mail
 * uses too; false when it names only another kind of number; null when it names neither.
 */
private fun CodeLine.labels(code: Candidate): Boolean? =
    when {
        words.any { it.namesCandidate(code) } -> true
        words.any { it.warns } -> false
        else -> null
    }

/**
 * Whether the text from [start] until [end] is at most [gap] words in one sentence, names no other
 * kind of number, and holds no other code.
 */
private fun CodeLine.clearBetween(
    start: Int,
    end: Int,
    gap: Int,
): Boolean {
    if (end < start || end - start > MAX_GAP_CHARS || SENTENCE_END.containsMatchIn(text.substring(start, end))) {
        return false
    }
    val between = start until end
    return words.count { it.range.first in between } <= gap &&
        words.none { it.warns && it.range.first in between } &&
        candidates.none { it.range.first in between }
}

private const val MAX_CHARS = 20_000
private const val MAX_GAP_CHARS = 40
private const val LABEL_GAP = 4
private const val LABEL_AFTER_GAP = 5
private const val COMMAND_GAP = 2

/** The end of a sentence, which a code and the word naming it never stand across. */
private val SENTENCE_END = Regex("""[.!?]\s""")

/** What may frame a code alone on its line: quotes, brackets, a colon, a full stop. */
private const val FRAMES = " \"'“”«»()[]*:."
