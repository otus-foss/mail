package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords

private const val TRIAL = "(?:free )?trial(?: period)?"
private const val TEST = "(?:testphase|testzeitraum|testabo|probeabo|probezeitraum|probemonat)"
private const val ESSAI = "(?:essai gratuit|période d'essai)"
private const val PROVA = "(?:prova gratuita|periodo di prova)"

private val ENDS =
    overlappingWords(
        listOf("$TRIAL (?:ends|will end|expires|will expire)(?: on)?", "trial end date") +
            listOf("$TEST (?:endet am|läuft bis)", "ende der testphase") +
            listOf("$ESSAI (?:se termine|se terminera|prend fin|prendra fin|expire) le") +
            listOf("fin de l'essai", "fin de la période d'essai") +
            listOf("$PROVA (?:termina|terminerà|scade|scadrà|finisce) il"),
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

/** "endet deine kostenlose Testphase". */
private val GERMAN_ENDS = overlappingWords(listOf("endet"))
private val GERMAN_TRIAL = overlappingWords(listOf("\\p{L}{0,12}$TEST"))
private val OTHER_END = Regex("""[,;]""")

/** The phrases on this line that the end of a trial may follow. */
internal fun DateLine.trialCues(): List<Cue> =
    cues(DateKind.TrialEnd, ENDS) + cues(DateKind.TrialEnd, RUNS_OUT, follows = OUT)

/** The phrases on this line that the end of a trial may stand before. */
internal fun DateLine.trialAfterCues(): List<Cue> =
    cues(DateKind.TrialEnd, AFTER) +
        spanCues(DateKind.TrialEnd, GERMAN_ENDS, GERMAN_TRIAL, MOST_BETWEEN, OTHER_END)

private const val MOST_BETWEEN = 4
