package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsAfter
import com.otusfoss.mail.core.text.wordsBefore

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
    val words = POLITELY_IF.replace(WHETHER.replace(NO_CONDITION.replace(sentence, " "), " "), " ")
    val refused =
        CANCELLING.containsMatchIn(words) ||
            CONDITION.containsMatchIn(words) ||
            negatesAnAct(words) ||
            REWARD.containsMatchIn(sentence)
    return !refused &&
        (
            isRequested(sentence, place) || POLITELY_IF.containsMatchIn(sentence) ||
                ASKED_TO_PAY.containsMatchIn(sentence) ||
                isQuestion(sentence, place) || isObliged(sentence) ||
                owesWhatWasNamed(sentence, before) || NEEDED.containsMatchIn(sentence) ||
                isTold(sentence, place) || VERB_THEN_READER.containsMatchIn(sentence)
        )
}

/** Whether "can" or its kin governs the phrase at [range] and grants, unless its sentence asks with it. */
internal fun DateLine.isGranted(range: IntRange): Boolean {
    val around = sentence(range)
    val said = folded.substring(around)
    return isMayGoverning(range) && !POLITELY_IF.containsMatchIn(said) && !ASKED_TO_PAY.containsMatchIn(said) &&
        !asksWithPlease(said) && !isQuestion(said, range.first - around.first)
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
        (COULD_YOU.find(sentence) ?: DO_YOU.find(sentence))
            ?.takeUnless { NOTHING_DUE.containsMatchIn(sentence) }
            ?.range
            ?.last
            ?.takeIf { it < place && QUESTION_ENDS.any(sentence.trimEnd()::endsWith) }
    return asked != null &&
        !OTHER_CLAUSE.containsMatchIn(sentence.substring(asked + 1, place)) &&
        !NO_ASKING.containsMatchIn(sentence.substring(asked + 1)) &&
        !LURES.containsMatchIn(sentence.substring(asked + 1))
}

/** "Could you settle it by Friday please.": the "please" asks, whatever mark ends the sentence. */
private fun asksWithPlease(sentence: String): Boolean =
    COULD_YOU.containsMatchIn(sentence) &&
        PLEASE.containsMatchIn(NOTE.replace(sentence, " ")) &&
        !TELLS_ANOTHER.containsMatchIn(sentence) &&
        !NOTHING_DUE.containsMatchIn(sentence) &&
        !LURES.containsMatchIn(sentence)

private fun DateLine.isMayGoverning(range: IntRange): Boolean {
    val before = folded.wordsBefore(range.first, CLAUSE)
    val start =
        CLAUSE_END
            .findAll(before)
            .lastOrNull()
            ?.range
            ?.last
            ?.plus(1) ?: 0
    val after = folded.wordsAfter(range.first, CLAUSE)
    val end = CLAUSE_END.find(after)?.range?.first ?: after.length
    return MAY.containsMatchIn(before.substring(start) + after.substring(0, end))
}

private fun isObliged(sentence: String): Boolean =
    namesWhatIsOwed(sentence) &&
        !NOT_THE_READERS_DUTY.containsMatchIn(sentence) &&
        !HANDED_IN_BY_ANOTHER.containsMatchIn(sentence) &&
        (BILL_MUST.containsMatchIn(sentence) || (FILING.containsMatchIn(sentence) && THEIRS.containsMatchIn(sentence)))

/** Whether "it" must be paid, and the sentence [before] names the bill that it stands for. */
private fun owesWhatWasNamed(
    sentence: String,
    before: String,
): Boolean = STANDS_FOR_IT.matchesAt(sentence, 0) && BILL_MUST.containsMatchIn(sentence) && namesWhatIsOwed(before)

/** Whether a verb that opens a clause, or paying as a noun, leads to the phrase at [place]. */
private fun isTold(
    sentence: String,
    place: Int,
): Boolean =
    CLAUSE_OPENING
        .findAll(sentence)
        .map { it.range.last + 1 }
        // A semicolon ends what a verb before it asked for.
        .filter { it > sentence.lastIndexOf(';', place) }
        .takeWhile { it <= place }
        .any { opening ->
            IMPERATIVE.matchAt(sentence, opening) != null ||
                PAYING_NOUN.matches(sentence.substring(opening, place))
        }

private fun negatesAnAct(words: String): Boolean =
    ACTS.findAll(words).any {
        val before = words.wordsBefore(it.range.first, BEFORE_ACT)
        NEGATION.containsMatchIn(before + it.value + words.wordsAfter(it.range.last + 1, AFTER_ACT))
    }

/**
 * How an Italian bill asks: "Può pagare con bonifico entro il", with a word for how or what between
 * the verb and the day, and no discount for doing so. A bare "Puoi pagare entro il" only allows it.
 */
private val ASKED_TO_PAY =
    foldedRegex(
        """^(?![^.!?]{0,120}sconto)[^.!?]{0,80}?(?<![\p{L}])(?:può|puoi|potete) (?:(?:pagare|versare|saldare)""" +
            """(?! entro(?![\p{L}]))|effettuare il (?:pagamento|versamento|bonifico))(?![\p{L}])""" +
            """[^.!?]{0,80}?(?<![\p{L}])entro(?![\p{L}])""",
    )

/** "Could you send the following by Monday:" asks as a question does, with its list to come. */
private val QUESTION_ENDS = listOf("?", ":")

private const val BEFORE_ACT = 25
private const val AFTER_ACT = 20
private const val CLAUSE = 120

private val CLAUSE_OPENING = Regex("""^|[;:!?,.] """)

/** A comma, a word such as "so" or "damit", or an "or" before another "can" starts another clause. */
private val CLAUSE_END =
    foldedRegex(
        """[,;!?]|\. (?!\d)| (?:so|damit|afin|pour que|cosi|perche|whether|if|ob) |""" +
            """ (?:or|and|und|oder|ou|et|e|o) (?=(?:[\p{L}']{1,20} ){0,3}?$CAN(?![\p{L}]))""",
    )

private val PLEASE =
    wholeWords(listOf("please", "bitte", "s'il (?:vous|te) plaît", "per favore", "per piacere"))

/** "Could you please tell Anna that she has to pay": Anna's duty. */
internal val TELLS_ANOTHER =
    foldedRegex(
        """(?<![\p{L}])(?:(?:tell|remind|inform) (?!me |us )|""" +
            """(?:ausrichten|sagen|dire|rappeler|ricordare)(?![\p{L}]))""" +
            """[^.!?]{0,30}?(?<![\p{L}])(?:that|to|dass|que|qu'\p{L}{2,5}|che|di)(?![\p{L}])""",
    )

/** Questions a sender would like answered, and no deadline. */
private val NOTHING_DUE =
    wholeWords(
        listOf("survey", "feedback", "review", "demo", "call", "rate us", "umfrage", "bewertung", "sondage", "avis") +
            listOf("sondaggio", "recensione", "quiz"),
    )

/** "Would you like to" offers and "can you believe" marvels; neither asks for anything. */
private val NO_ASKING =
    wholeWords(listOf("like to", "like a", "believe", "imagine", "guess", "resist", "afford", "wait"))

/** "that", "whether" and "when" lead to what someone else does or to what the reader is asked to tell. */
private val OTHER_CLAUSE =
    Regex("[,;:]|" + wholeWords(listOf("that", "whether", "when", "dass", "ob", "wann", "que", "quand", "che")).pattern)

private const val CAN =
    """(?:can|$MAY_VERB|could|kann|kannst|können|könnt|pouvez|peux|peut|pourrez|puoi|puo|potete|potrai)"""

private val MAY = foldedRegex("""(?<![\p{L}])$CAN(?![\p{L}])""")

private val NEGATION =
    Regex(
        """(?<![\p{L}])(?:not|no|nothing|never|nicht|nichts|kein\p{L}{0,2}|pas|rien|aucune?|non|niente|nulla)""" +
            """(?![\p{L}])|n't""",
    )

private const val SENDS_IT_IN =
    "genitor|famigli|partecip|iscritt|student|alunn|allie|candidat|richiedent|interessat|client|inquilin|condomin|soci"

/** "Dalle ore 9", "dal sito", "dal ricevimento". */
private const val NO_PERSON =
    "ore|sito|portale|ricev|giorno|mese|prim|luned|marted|mercoled|gioved|venerd|sabat|domenic"

/** "Va compilato dal medico": somebody else hands it in. Parents and members may be the readers. */
internal val HANDED_IN_BY_ANOTHER =
    foldedRegex(
        """(?<![\p{L}])(?:va|vanno|essere|viene|vengono) \p{L}{2,14}[tsr][oaie] """ +
            """(?:[\p{L}']{1,10} ){0,2}?(?:(?:dal|dallo|dalla|dai|dagli|dalle) |dall')""" +
            """(?!\d|$SENDS_IT_IN|$NO_PERSON)""",
    )

/** "Nessun modulo va consegnato", a firm's paper, or one that comes to the reader. */
private val NOT_THE_READERS_DUTY =
    foldedRegex(
        """(?<![\p{L}])(?:nessun[oa]?|(?:delle|dalle) (?:imprese|aziende|ditte)|(?:dall|dell)'impresa|""" +
            """a (?:voi|te))(?![\p{L}])""",
    )

private val CONDITION =
    wholeWords(listOf("if", "unless", "in case", "falls", "sofern", "wenn", "si", "se", "s'il", "qualora"))
