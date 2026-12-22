package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** "The trade pact auto-renews" is nobody's subscription. */
internal fun DateLine.isTheReadersPlan(
    cue: Cue,
    sentence: String,
    context: SourceContext,
): Boolean =
    "auto-renew" !in folded.substring(cue.range) ||
        context.renews ||
        OF_THE_READER.containsMatchIn(sentence) ||
        speaksOfAPlan("${context.subject} $sentence")

/** A court case is a trial too, so "the trial ends" needs a mail about an account or a subscription. */
internal fun isTheReadersTrial(
    sentence: String,
    context: SourceContext,
): Boolean = !THE_TRIAL.containsMatchIn(sentence) || context.renews || context.words.account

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
    Regex("""^["' ]*(?:yes|ja|oui|si|no|nein|non|you can|absolutely|of course|naturlich|certo)(?![\p{L}])""")
