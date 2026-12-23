package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords

private const val TRIAL = "(?:\\d{1,3}[ -]day )?(?:free )?trial(?: period)?"
private const val TEST =
    "(?:testphase|testzeitraum|testversion|testabo|probeabo|probezeitraum|probemonat)(?: von \\d{1,3} tagen)?"
private const val ESSAI = "(?:essai gratuit|période d'essai(?: gratuite?)?)(?: de \\d{1,3} jours)?"
private const val PROVA = "(?:prova gratuita|periodo di prova(?: gratuit[oa])?)(?: di \\d{1,3} giorni)?"
private const val FREE_TIME = "free (?:month|week)"
private const val ENDING = "(?:ends|will end|expires|will expire|is ending|is set to expire|runs until|runs out)"

private val ENDS =
    overlappingWords(
        listOf("$TRIAL $ENDING(?: on)?", "$FREE_TIME $ENDING(?: on)?", "trial end date") +
            listOf("$TEST (?:endet am|endet|läuft bis)", "ende der testphase") +
            listOf("$ESSAI (?:se termine|se terminera|prend fin|prendra fin|expire)(?: le)?") +
            listOf("fin de l'essai", "fin de la période d'essai", "fine della prova(?: gratuita)?") +
            listOf("last day of (?:your|the) (?:\\d{1,3}[ -]day )?(?:free )?trial(?: is)?") +
            listOf("letzte tag (?:deiner|ihrer|der) (?:testphase|testversion|testzeit)(?: ist)?") +
            listOf("dernier jour de (?:votre|ton) essai(?: gratuit)?(?: est)?") +
            listOf("ultimo giorno (?:della (?:tua |sua )?prova|del (?:tuo |suo )?periodo di prova)(?: è)?") +
            listOf("$PROVA (?:termina|terminerà|scade|scadrà|finisce)(?: il)?"),
    )

/** "läuft am 29.01. ab" puts its verb after the date. */
private val RUNS_OUT = overlappingWords(listOf("$TEST läuft am"))
private val OUT = Regex(""" ?(?:um [\d:. ]{1,8}(?:uhr )?)?ab(?![\p{L}])""")

private val AFTER =
    overlappingWords(
        listOf("your $TRIAL (?:ends|will end)") +
            listOf("(?:votre |ton )?$ESSAI (?:se termine|se terminera|prend fin|prendra fin|expire)") +
            listOf("$PROVA (?:termina|terminerà|scade|scadrà|finisce)"),
    )

/** A trial and its end with the product's name between: "essai gratuit de Planwise se termine le". */
private val TRIAL_OF =
    overlappingWords(listOf("$TRIAL (?:of|for)", "$FREE_TIME (?:of|with)", "\\p{L}{0,12}$TEST", ESSAI, PROVA))
private val ENDS_ON =
    overlappingWords(
        listOf("$ENDING on", "will end on", "endet am", "se termine le", "se terminera le") +
            listOf("prend fin le", "expire le", "termina il", "scade il", "finisce il"),
    )

/** "läuft am" ends a trial with "ab" after the date, and starts it with "an". */
private val RUNS_ON = overlappingWords(listOf("läuft am"))

/** "endet deine kostenlose Testphase". */
private val GERMAN_ENDS = overlappingWords(listOf("endet"))
private val GERMAN_TRIAL = overlappingWords(listOf("\\p{L}{0,12}$TEST"))
private val OTHER_END = Regex("""[,;]""")

/** "You're trying Planwise free until": what is tried for nothing ends as a trial does. */
private val TRYING =
    overlappingWords(
        listOf("you(?:'re| are) (?:trying|testing)", "du testest", "sie testen", "ihr testet") +
            listOf("vous (?:essayez|testez)", "tu (?:essaies|testes)", "stai provando", "sta provando"),
    )
private val FREE =
    Regex("""(?<![\p{L}])(?:free|gratis|kostenlos|gratuit(?:ement|e)?|gratuitamente)(?![\p{L}])""")
private val UNTIL = overlappingWords(listOf("until", "till", "bis zum", "bis", "jusqu'au", "fino al"))

/** The phrases on this line that the end of a trial may follow. */
internal fun DateLine.trialCues(): List<Cue> =
    cues(DateKind.TrialEnd, ENDS) +
        cues(DateKind.TrialEnd, RUNS_OUT, follows = OUT) +
        spanCues(DateKind.TrialEnd, TRIAL_OF, ENDS_ON, MOST_BETWEEN, OTHER_END) +
        spanCues(DateKind.TrialEnd, TRIAL_OF, RUNS_ON, MOST_BETWEEN, OTHER_END).map { it.copy(follows = OUT) } +
        trialOnTheRunCues()

/** The phrases on this line that the end of a trial may stand before. */
internal fun DateLine.trialAfterCues(): List<Cue> =
    cues(DateKind.TrialEnd, AFTER) +
        spanCues(DateKind.TrialEnd, GERMAN_ENDS, GERMAN_TRIAL, MOST_BETWEEN, OTHER_END)

private const val MOST_BETWEEN = 4

/** The stretch from "du testest" to "bis zum", in a sentence that says it costs nothing. */
private fun DateLine.trialOnTheRunCues(): List<Cue> =
    spanCues(DateKind.TrialEnd, TRYING, UNTIL, MOST_UNTIL, OTHER_END)
        .filter { FREE.containsMatchIn(folded.substring(it.range.first, clauseEnd(it.range.last))) }

/** Where the clause of the date after [place] ends, so that "free" speaks of the trial and its day. */
private fun DateLine.clauseEnd(place: Int): Int {
    val comma = folded.indexOf(',', place)
    val sentence = sentence(place..place).last + 1
    return if (comma < 0) sentence else minOf(comma, sentence)
}

private const val MOST_UNTIL = 6
