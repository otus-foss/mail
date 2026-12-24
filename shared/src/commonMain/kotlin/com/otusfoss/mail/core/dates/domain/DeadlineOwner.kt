package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wordsBefore

/**
 * Whether "the filing deadline for" and its likes at [cue] is told to everyone: its sentence names no
 * reader, neither it nor the next asks anything, and it is no label over its day.
 */
internal fun DateLine.isAnyonesDeadline(
    cue: Cue,
    context: SourceContext,
): Boolean {
    val named = folded.wordsBefore(cue.range.first, QUALIFIER) + folded.substring(cue.range)
    if (!NAMED_DEADLINE.containsMatchIn(named) || isLabel(cue.range)) return false
    val around = sentence(cue.range)
    val next = if (around.last + 1 < folded.length) sentenceText(around.last + 2..around.last + 2) else context.below
    val own = folded.substring(around)
    return !THE_READER.containsMatchIn(own) && !REQUESTS.containsMatchIn("$own $next")
}

private const val QUALIFIER = 20

/** A deadline with the name of what is handed in, which others have too. */
private val NAMED_DEADLINE =
    Regex(
        """(?<![\p{L}])(?:(?:filing|application|submission|entry|registration|enrol{1,2}ment|nomination|bidding|""" +
            """tender) deadline|deadline for)(?![\p{L}])""",
    )

private val THE_READER =
    Regex(
        """(?<![\p{L}])(?:you|your|yours|you're|you've|sie|ihr\p{L}{0,2}|du|dein\p{L}{0,2}|vous|votre|vos)""" +
            """(?![\p{L}])""",
    )
