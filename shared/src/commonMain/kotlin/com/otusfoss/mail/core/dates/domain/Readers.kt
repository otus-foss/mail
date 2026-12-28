package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** "The trade pact auto-renews" is nobody's subscription. */
internal fun isTheReadersPlan(
    sentence: String,
    context: SourceContext,
): Boolean =
    "auto-renew" !in sentence.lowercase() ||
        context.renews ||
        OF_THE_READER.containsMatchIn(sentence) ||
        speaksOfAPlan("${context.subject} $sentence")

/** A court case is a trial too, so "the trial ends" needs a mail about an account or a subscription. */
internal fun isTheReadersTrial(
    sentence: String,
    context: SourceContext,
): Boolean =
    !isProbation(sentence, context) &&
        (!THE_TRIAL.containsMatchIn(sentence) || context.renews || context.words.account)

/** "Période d'essai" and "periodo di prova" are an employee's probation too. */
private fun isProbation(
    sentence: String,
    context: SourceContext,
): Boolean {
    val around = "${context.subject} $sentence ${context.near}"
    return !context.renews && EMPLOYMENT.containsMatchIn(around) && !FOR_NOTHING.containsMatchIn(around)
}

private val EMPLOYMENT =
    foldedRegex(
        """(?<![\p{L}])(?:contrat de travail|contrat d'embauche|embauche|salarié|employeur|""" +
            """contratto di lavoro|rapporto di lavoro|assunzione|datore di lavoro|dipendente)""",
    )
private val FOR_NOTHING = foldedRegex("""(?<![\p{L}])(?:gratuit|gratuitement|gratuita|gratuito|gratis)""")

private val THE_TRIAL = wholeWords(listOf("the trial (?:ends|will end)"))
private val OF_THE_READER = wholeWords(listOf("your", "my", "ihre?[mnrs]?", "votre", "tuo", "tua", "suo", "sua"))

/** A question the mail answers itself, as an FAQ does. */
internal fun DateLine.isAnswered(
    around: IntRange,
    below: String,
): Boolean {
    if (!folded.substring(around).trimEnd().endsWith('?')) return false
    val rest = folded.substring(around.last + 1).trim()
    return ANSWER.containsMatchIn(rest.ifEmpty { below })
}

private val ANSWER =
    foldedRegex(
        """^["' ]*(?:yes|ja|oui|si|no|nein|non|""" +
            """you can(?! (?:also |either )?(?:pay|settle|transfer|send|return|do))|""" +
            """absolutely|of course|natürlich|certo)(?![\p{L}])""",
    )
