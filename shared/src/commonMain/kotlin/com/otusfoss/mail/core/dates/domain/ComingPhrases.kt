package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/*
 * A visit at the reader's home: a sentence that sends somebody there gives its day without a time.
 */

private val HOME =
    wholeWords(
        listOf("bei (?:ihnen|dir|euch) (?:vorbei|zu ?hause)", "zu (?:ihnen|dir|euch) nach hause") +
            listOf("(?:at|to) your (?:property|home|house|address|premises)", "à (?:votre|ton) domicile") +
            listOf("chez (?:vous|toi)", "a casa (?:tua|sua|vostra)", "da (?:te|voi)") +
            listOf("(?:al|presso il) (?:suo|tuo|vostro) domicilio", "presso la (?:sua|tua|vostra) abitazione"),
    )
private val COMES =
    wholeWords(
        listOf("come", "comes", "call", "calls", "visit", "visits", "attend", "drop by", "kommt", "kommen") +
            listOf("vorbeikommt", "vorbeikommen", "besucht", "passera", "passeront", "viendra", "viendront") +
            listOf("interviendra", "verrà", "verranno", "passerà", "passeranno"),
    )

/** A rule "comes into effect" and "incoming calls" are a noun: neither brings anybody. */
private val NOBODY_COMES =
    wholeWords(
        listOf("comes? into (?:effect|force|place)", "(?:incoming|outgoing|phone|telephone|nuisance|the|all) calls"),
    )

/** A parcel that comes to the door is a delivery, whoever carries it; a collector or snow is no visit. */
private val CARRIER =
    wholeWords(
        listOf("driver", "courier", "fahrer", "kurier", "chauffeur", "corriere") +
            listOf("\\p{L}{0,12}sammlung", "door-to-door", "porte-à-porte", "porta a porta", "collecte", "raccolta") +
            listOf("bins", "rubbish", "\\p{L}{0,12}abfuhr", "poubelles", "rifiuti") +
            listOf("snow", "rain", "storms?", "schnee", "regen", "sturm", "gewitter", "neige", "pluie", "orages?") +
            listOf("tempête", "neve", "pioggia", "temporale", "tempesta"),
    )

/** The days on which a sentence of this line sends somebody to the reader's home. */
internal fun DateLine.homeMentions(context: SourceContext): List<Mention> =
    if (!HOME.containsMatchIn(folded)) {
        emptyList()
    } else {
        dates.indices.filterNot(::crowded).mapNotNull { homeMention(dates[it], context) }
    }

private fun DateLine.homeMention(
    date: WrittenDate,
    context: SourceContext,
): Mention? {
    val around = sentence(date.range)
    val sentence = folded.substring(around)
    val place = HOME.find(sentence)?.range
    val comes =
        place != null && COMES.containsMatchIn(NOBODY_COMES.replace(sentence, " ")) && isSettledVisit(sentence)
    if (!comes || isADelivery("${context.subject} $sentence")) return null
    val cue = Cue(DateKind.Event, around.first + place.first..around.first + place.last)
    return mention(
        date,
        cue,
        cue.range.first > date.range.first,
        context,
    ).takeUnless { isStartOrLimit(date, cue.range) }
}

/** Whether [sentence], folded, names a visit that is neither off nor only proposed. */
internal fun isSettledVisit(sentence: String): Boolean = nothingIsOff(sentence) && !PROPOSED.containsMatchIn(sentence)

private val PROPOSED =
    foldedRegex(
        """\?|(?<![\p{L}])(?:can|could|$MAY_VERB|might|would you like|kann|können|könnte|könnten|peut|pouvons|""" +
            """pouvez|puo|possiamo|potremmo|potete)(?![\p{L}])""",
    )

internal fun isADelivery(words: String): Boolean = speaksOfParcels(words) || CARRIER.containsMatchIn(words)
