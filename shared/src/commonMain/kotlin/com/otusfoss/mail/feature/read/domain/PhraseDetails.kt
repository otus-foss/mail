package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.text.folded

// Match the original string so offsets stay valid even if case folding changes its length.
internal fun String.detail(phrase: Phrase): Phrase {
    val sentence = substring(phrase.range.start, phrase.range.endExclusive)
    val time = sentence.bookingTime()
    if (time != null) return phrase.detail(time)
    if (QUALIFIER.containsMatchIn(sentence)) return phrase
    val request = DIRECT_REQUEST.matchEntire(sentence)?.takeUnless { CONDITIONAL.containsMatchIn(sentence) }
    val action = request?.groups?.get(1)
    if (action != null) {
        val compact = phrase.detail(action)
        if (request.groups[2]?.value == "?") {
            val range = compact.range.copy(endExclusive = phrase.range.endExclusive)
            return Phrase(range, compact.words, phrase.signals)
        }
        return compact.rescore(sentence.substring(0, action.range.last + 1))
    }
    val condition = DEADLINE_CONDITION.matchEntire(sentence)
    val clause = condition?.groups?.get(1) ?: return phrase
    val task = condition.groups[2] ?: return phrase
    // Score the task itself but never display it without the conditional subject.
    return phrase.detail(clause).rescore(task.value)
}

private fun Phrase.detail(group: MatchGroup): Phrase {
    val start = range.start + group.range.first
    return Phrase(HighlightRange(start, start + group.value.length), group.value.wordCount(), signals)
}

internal fun String.bookingTime(): MatchGroup? = BOOKING.matchEntire(this)?.groups?.get(1)

private const val TIME = """(?:[01]?\d|2[0-3]):[0-5]\d"""
private val BOOKING =
    Regex(
        """(?:i|we)(?:['’]ve| have)? (?:booked|reserved|confirmed) (?:the |a |our )?""" +
            """(?:room|table|studio|meeting|appointment|space|court|session|slot)(?: [a-z]?\d+)? """ +
            """(from $TIME to $TIME[.!]?)""",
        RegexOption.IGNORE_CASE,
    )

private fun Phrase.rescore(value: String): Phrase =
    Phrase(range, words, value.folded().signals(value.wordCount(), emphasized = false, standalone = false))

private const val ACTION =
    "bring|send|deliver|return|take|collect|submit|upload|drop off|review|check|confirm|choose|approve|sign"
private val CONDITIONAL = Regex("""\bif\b""", RegexOption.IGNORE_CASE)
private val DIRECT_REQUEST =
    Regex(
        """(?:can|could|would) you (?:please )?((?:$ACTION) [^?!;]{2,120}?)( and (?:see|tell|let me know|check) .+\?|\?)""",
        RegexOption.IGNORE_CASE,
    )
private val DEADLINE_CONDITION =
    Regex(
        """[^?!;]{2,150} (if (?:we|you) ((?:$ACTION) [\p{L}\p{N} '’\-]{1,55} by [\p{L}\p{N} :\-]{2,55}[.!]?))""",
        RegexOption.IGNORE_CASE,
    )
private val QUALIFIER =
    Regex(
        """\b(?:unless|except|only|not|no|never|instead|or|but|provided|without|until|before|after|cannot|might|couldn['’]t|won['’]t|can['’]t)\b""",
        RegexOption.IGNORE_CASE,
    )
