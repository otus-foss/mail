package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether [sentence] asks its reader to pay or hand in by the date the phrase at [place] leads to,
 * as "by" and "bis" need it to. Only known forms of asking count, so someone else's promise gives
 * nothing: a request or a question, the reader's or the bill's obligation, a verb that opens a
 * clause, or paying as a noun. One about cancelling, with a condition or a negation asks for nothing.
 */
internal fun asks(
    sentence: String,
    place: Int,
    before: String = "",
): Boolean {
    val words = WHETHER.replace(NO_CONDITION.replace(sentence, " "), " ")
    val refused = CANCELLING.containsMatchIn(words) || CONDITION.containsMatchIn(words) || negatesAnAct(words)
    return !refused &&
        (
            isRequested(sentence) || isQuestion(sentence, place) || isObliged(sentence) ||
                owesWhatWasNamed(sentence, before) || NEEDED.containsMatchIn(sentence) ||
                isTold(sentence, place) || VERB_THEN_READER.containsMatchIn(sentence)
        )
}

/** Whether "can" or its kin governs the phrase at [range] and grants, unless its sentence asks with it. */
internal fun DateLine.isGranted(range: IntRange): Boolean {
    val around = sentence(range)
    return isMayGoverning(range) && !isQuestion(folded.substring(around), range.first - around.first)
}

/**
 * Whether [sentence] is a question that asks its reader for an act by the date the phrase at [place]
 * leads to: "Can you transfer it by …?". Nothing may open another clause in between.
 */
private fun isQuestion(
    sentence: String,
    place: Int,
): Boolean {
    val asked =
        COULD_YOU
            .find(sentence)
            ?.takeUnless { NOTHING_DUE.containsMatchIn(sentence) }
            ?.range
            ?.last
            ?.takeIf { it < place && sentence.trimEnd().endsWith('?') }
    return asked != null &&
        !OTHER_CLAUSE.containsMatchIn(sentence.substring(asked + 1, place)) &&
        sentence.substring(asked + 1).let { ACTS.containsMatchIn(it) || SPLIT_VERB.containsMatchIn(it) }
}

private fun DateLine.isMayGoverning(range: IntRange): Boolean {
    val before = folded.substring(maxOf(0, range.first - CLAUSE), range.first)
    val start =
        CLAUSE_END
            .findAll(before)
            .lastOrNull()
            ?.range
            ?.last
            ?.plus(1) ?: 0
    val after = folded.substring(range.first, minOf(folded.length, range.last + CLAUSE))
    val end = CLAUSE_END.find(after)?.range?.first ?: after.length
    return MAY.containsMatchIn(before.substring(start) + after.substring(0, end))
}

private fun isRequested(sentence: String): Boolean {
    val said = NOTE.replace(sentence, " ")
    return REQUESTS.findAll(said).any { request ->
        val clause = said.substring(request.range.last + 1).removePrefix(",")
        val end = CLAUSE_BREAK.find(clause)?.range?.first ?: clause.length
        ACTS.containsMatchIn(clause.substring(0, end)) || splitsAround(clause, end)
    }
}

/**
 * Whether a parted verb opens before [end]; its other part may stand past a comma, such as the one
 * in "bis Montag, 25. Januar, eurem Kind mit".
 */
private fun splitsAround(
    clause: String,
    end: Int,
): Boolean = SPLIT_VERB.find(clause)?.let { it.range.first < end } == true

private fun isObliged(sentence: String): Boolean =
    OWED.containsMatchIn(sentence) &&
        (BILL_MUST.containsMatchIn(sentence) || (FILING.containsMatchIn(sentence) && THEIRS.containsMatchIn(sentence)))

/** Whether "it" must be paid, and the sentence [before] names the bill that it stands for. */
private fun owesWhatWasNamed(
    sentence: String,
    before: String,
): Boolean = STANDS_FOR_IT.matchesAt(sentence, 0) && BILL_MUST.containsMatchIn(sentence) && OWED.containsMatchIn(before)

/** Whether a verb that opens a clause, or paying as a noun, leads to the phrase at [place]. */
private fun isTold(
    sentence: String,
    place: Int,
): Boolean =
    CLAUSE_OPENING
        .findAll(sentence)
        .map { it.range.last + 1 }
        .takeWhile { it <= place }
        .any { opening ->
            IMPERATIVE.matchAt(sentence, opening) != null ||
                PAYING_NOUN.matches(sentence.substring(opening, place))
        }

private fun negatesAnAct(words: String): Boolean =
    ACTS.findAll(words).any {
        val from = maxOf(0, it.range.first - BEFORE_ACT)
        NEGATION.containsMatchIn(words.substring(from, minOf(words.length, it.range.last + AFTER_ACT)))
    }

private const val BEFORE_ACT = 25
private const val AFTER_ACT = 20
private const val CLAUSE = 120

private val CLAUSE_OPENING = Regex("""^|[;:!?,.] """)
private val CLAUSE_BREAK = Regex("""[;!?]|, """)

/** A comma or a word such as "so" or "damit" starts another clause, with its own "can". */
private val CLAUSE_END = Regex("""[,;!?]|\. (?!\d)| (?:so|damit|afin|pour que|cosi|perche) """)

/** Questions a sender would like answered, and no deadline. */
private val NOTHING_DUE =
    wholeWords(
        listOf("survey", "feedback", "review", "demo", "call", "umfrage", "bewertung", "sondage", "avis") +
            listOf("sondaggio", "recensione", "quiz"),
    )

/** "that", "whether" and "when" lead to what someone else does or to what the reader is asked to tell. */
private val OTHER_CLAUSE =
    Regex("[,;:]|" + wholeWords(listOf("that", "whether", "when", "dass", "ob", "wann", "que", "quand", "che")).pattern)

private val MAY =
    Regex(
        """(?<![\p{L}])(?<!\d )(?:can|may(?! ?\d)|could|kann|kannst|konnen|konnt|pouvez|peux|peut|pourrez|""" +
            """puoi|puo|potete|potrai)(?![\p{L}])""",
    )

private val NEGATION =
    Regex(
        """(?<![\p{L}])(?:not|no|nothing|never|nicht|nichts|kein\p{L}{0,2}|pas|rien|aucune?|non|niente|nulla)""" +
            """(?![\p{L}])|n't""",
    )

private val CONDITION =
    wholeWords(listOf("if", "unless", "in case", "falls", "sofern", "wenn", "si", "se", "s'il", "qualora"))
