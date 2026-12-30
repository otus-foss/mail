package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.openingGroup
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/*
 * A visit said in the active voice, often without a time: somebody has been booked for the reader,
 * or the sender promises to come to them, or invites them over in answer to their enquiry. It counts
 * only when the whole mail names one day ahead.
 */

/** The visit that a sentence of [lines] promises, on the only day [ahead]. */
internal fun promisedDates(
    lines: List<DateLine>,
    context: SourceContext,
    ahead: Set<LocalDate>,
): List<Mention> {
    if (ahead.size != 1 || context.words.advert) return emptyList()
    val enquired = lines.any { ENQUIRY_ANSWERED.containsMatchIn(it.folded) || SEE_YOU.containsMatchIn(it.folded) }
    return lines.flatMap { line ->
        line.dates.indices
            .filterNot(line::crowded)
            .mapNotNull { line.promised(line.dates[it], context, enquired) }
    }
}

private fun DateLine.promised(
    date: WrittenDate,
    context: SourceContext,
    enquired: Boolean,
): Mention? {
    val around = sentence(date.range)
    val said = folded.substring(around)
    val time = timeBeside(date, around)
    val written = text.substring(around)
    val coming = comingIn(said, written)?.takeIf { stands(said, around(date, time, around)) }
    val welcome =
        time
            ?.takeIf {
                enquired && !said.trimEnd().endsWith('?') &&
                    isWelcomed(invitingClause(said, it.value.end - around.first))
            }?.takeUnless { isALimit(around(date, it, around).lead) }
    // Of an invitation only the modal is the cue, since German puts its verb after the date.
    val words = coming ?: welcome?.let { invitationIn(said) }
    return words?.takeUnless { isSomebodyElses(said, written) }?.let {
        val cue = Cue(DateKind.Event, around.first + it.first..around.first + it.last, time = time?.value)
        mention(date, cue, cue.range.first > date.range.first, context)
    }
}

/** The invitation ends with its clause: "…, so please don't be early" calls nothing off. */
private fun invitingClause(
    said: String,
    timeEnd: Int,
): String {
    val comma = said.indexOf(", ", timeEnd.coerceIn(0, said.length))
    return if (comma < 0) said else said.substring(0, comma)
}

/** A job's "it" says whom the sender comes for, any other coming has to name the reader. */
private fun comingIn(
    said: String,
    written: String,
): IntRange? {
    val named = PROMISED.find(said)?.range ?: sentToTheReader(said)
    return named?.takeIf { speaksToTheReader(said, written) || "da lei" in said } ?: comingToDoIt(said)
}

private fun stands(
    said: String,
    around: AroundDate,
): Boolean = !speaksAgainst(around) && !isADelivery(said) && !CHANGED.containsMatchIn(said)

private fun invitationIn(said: String): IntRange? = (MAY_COME.find(said) ?: COME_AT.find(said))?.openingGroup

/** "You can view it on Saturday at 11" sets a time, so an enquiry it answers is settled. */
internal fun isInvitedAtATime(sentence: String): Boolean = isWelcomed(sentence) && AT_AN_HOUR.containsMatchIn(sentence)

private val AT_AN_HOUR = Regex("""(?<![\p{L}])(?:at|um|a|alle) \d""")

/** "You can view it on Saturday": an answer to an enquiry, with nothing that calls it off. */
private fun isWelcomed(said: String): Boolean =
    invitationIn(said) != null && nothingIsOff(said) && !said.trimEnd().endsWith('?') &&
        !UNSETTLED.containsMatchIn(said) && !FOR_ANYONE.containsMatchIn(said)

/** "Kommen Sie am Samstag", "je vous propose de venir": asked over, with no "can" about it. */
private val COME_AT =
    foldedRegex(
        """(?<![\p{L}])(kommen sie|komm(?= (?:doch )?(?:am|um|bei))|venez|vieni|come (?:in|round|by|over)|""" +
            """je vous propose de (?:venir|passer)|nous vous proposons de (?:venir|passer)|""" +
            """nous vous invitons à (?:venir|passer)|i (?:can|will) show you (?:a)?round|""" +
            """ich (?:kann|zeige) (?:ihnen|dir|euch)(?=$SAME_SENTENCE{0,80}?zeigen)|""" +
            """je (?:peux|pourrai) vous (?:faire visiter|montrer)|posso (?:mostrarle|farle vedere)|""" +
            """venga(?= (?:pure )?(?:il \d|$WEEKDAY_WORDS)))(?![\p{L}])""",
    )

internal val FOR_ANYONE =
    wholeWords(
        listOf("every", "each", "open (?:day|evening|house)", "all welcome", "jede[nrs]?", "tag der offenen tür") +
            listOf("chaque", "tous les", "portes ouvertes", "ogni", "porte aperte"),
    )

/** "See you there": the sender counts on the visit they offer. */
private val SEE_YOU =
    wholeWords(
        listOf("see you (?:there|then)", "meet me (?:at|outside|by)", "wir sehen uns (?:dort|dann)") +
            listOf("on se voit (?:là-bas|alors)", "ci vediamo (?:lì|allora)"),
    )

private val PROMISED =
    wholeWords(
        WELCOMES +
            // English: booked for the reader, or coming to them.
            listOf(
                "we(?:'ve| have) (?:booked|arranged|scheduled) (?:an?|our|your|the) (?:\\p{L}{1,14} )?" +
                    "(?:engineer|technician|installer|fitter|surveyor|plumber|electrician|mechanic|cleaner|visit)",
                "(?:i|we)(?:'ll| will) be (?:with you" +
                    "(?! (?:in (?!the (?:morning|afternoon|evening))|on the (?:radio|air)|every|all|throughout))|" +
                    "round(?! (?:your way|to it)))",
                "(?:i|we)(?:'ll| will) (?:come|call|pop|drop) (?:round|over|by|in to you)(?! all)",
                "(?:our|your) (?:engineer|technician|installer|fitter|surveyor|plumber|electrician) " +
                    "(?:will|'ll) (?:be with you(?! in (?!the (?:morning|afternoon)))|visit|arrive|come)",
            ) +
            // German
            listOf(
                "wir haben (?:einen|eine|unsere?n?) [\\p{L}-]{0,20}(?:techniker|monteur|installateur)\\p{L}{0,2}" +
                    "$SAME_SENTENCE{0,60}?(?:gebucht|eingeplant|vereinbart|reserviert|aufgeboten)",
                "(?:ich komme|wir kommen)(?![\\p{L}])$SAME_SENTENCE{0,50}?(?:bei (?:ihnen|dir|euch)|vorbei)",
                "(?:unser|der) [\\p{L}-]{0,20}(?:techniker|monteur|installateur)\\p{L}{0,2} kommt",
            ) +
            // French
            listOf(
                "nous avons (?:reserve|programme|prevu|planifie|mandate) (?:un|une|notre) " +
                    "(?:technicien|intervention|installateur|passage|monteur)",
                "(?:je passerai|nous passerons|je viendrai|nous viendrons)(?=$SAME_SENTENCE{0,50}chez (?:vous|toi))",
                "(?:je passerai|nous passerons) (?:le |ce )?(?=lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)",
                "notre (?:technicien|installateur|monteur) (?:passera|viendra|interviendra)",
            ) +
            // Italian
            listOf(
                "abbiamo (?:prenotato|fissato|programmato|incaricato) (?:un|il nostro|l') ?(?:tecnico|intervento)",
                "(?:passero|passeremo|verro|verremo) " +
                    "(?:da (?:te|lei|voi)|(?=lunedi|martedi|mercoledi|giovedi|venerdi))",
                "(?:il nostro )?tecnico (?:passera|verra|sara da)",
            ),
    )

/** "I'm afraid we will be with you a week later than …" moves a visit. */
private val CHANGED =
    wholeWords(
        listOf("(?:later|earlier) than", "i'm afraid", "unfortunately", "später als", "früher als", "leider") +
            listOf("plus (?:tard|tôt) que", "malheureusement", "più (?:tardi|presto) (?:di|del)", "purtroppo"),
    )

private val ENQUIRY_ANSWERED =
    wholeWords(
        listOf("(?:thanks|thank you) for (?:your|the) (?:enquiry|inquiry|message|interest|note)") +
            listOf("(?:danke|besten dank) für (?:ihre|deine) (?:anfrage|nachricht|interesse)") +
            listOf("(?:vielen|herzlichen) dank für (?:ihre|deine) (?:anfrage|nachricht|interesse)") +
            listOf("merci (?:de|pour) (?:votre|ta) (?:demande|message|interet)", "merci de l'interet") +
            // An application is asked about as an enquiry is.
            listOf("your application", "(?:ihre|deine) bewerbung", "votre candidature") +
            listOf("(?:la sua|la tua) candidatura") +
            listOf(
                "grazie (?:per|della|del) (?:la sua |la tua |sua |tua |il suo |il tuo |il vostro )?" +
                    "(?:richiesta|messaggio|interesse)",
            ),
    )

private val MAY_COME =
    foldedRegex(
        """(?<![\p{L}])(sie können|du kannst|ihr könnt|you can|you are welcome to|you're welcome to|""" +
            """vous pouvez|tu peux|puo|puoi|potete)(?![\p{L}])$SAME_SENTENCE{0,90}?(?<![\p{L}])""" +
            """(?:anschauen|ansehen|besichtigen|vorbeikommen|view|come (?:and see|round|by|over)|""" +
            """visiter|venir(?: voir)?|passer|visitar(?:e|l[oa])|vederl[oa]|vedere|passare|venire)(?![\p{L}])""",
    )

private val UNSETTLED =
    Regex(
        """(?<![\p{L}])(?:if|unless|falls|wenn|sofern|si|se|qualora|""" +
            // "Jeudi à 18h ou le samedi" is a choice still to make.
            """(?:or|oder|ou|oppure) (?:(?:on|am|le|il) )?(?:$WEEKDAY_WORDS))(?![\p{L}])""",
    )
