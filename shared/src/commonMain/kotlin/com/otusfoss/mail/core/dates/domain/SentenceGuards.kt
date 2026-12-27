package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsBefore
import kotlinx.datetime.LocalDate

/** Whether [sentence], around [cue] and its date, lets the phrase say what it says. */
internal fun DateLine.allows(
    cue: Cue,
    date: WrittenDate,
    sentence: String,
    context: SourceContext,
): Boolean {
    val offers = OFFER.containsMatchIn(sentence.replace(NOT_AN_OFFER, " "))
    if (offers || !meets(cue, date, context)) return false
    return when (cue.kind) {
        DateKind.Due -> {
            stillDue(cue, date, sentence, context)
        }

        DateKind.Renewal -> {
            !negated(cue) && !saysItWillNotExtend(sentence) && isTheReadersPlan(sentence, context)
        }

        DateKind.TrialEnd -> {
            !negated(cue) && !IF_IT.containsMatchIn(folded.substring(0, cue.range.first)) &&
                isTheReadersTrial(sentence, context)
        }

        DateKind.Event -> {
            allowsVisit(cue, date, sentence, context)
        }
    }
}

private fun DateLine.allowsVisit(
    cue: Cue,
    date: WrittenDate,
    sentence: String,
    context: SourceContext,
): Boolean =
    !thanksToday(date, sentence, context.arrived) &&
        !saysWhenConfirmed(cue, date) &&
        !(cue.anew && movesNoVisit("${context.subject} $sentence")) &&
        !(cue.stay && isAboutGoods(sentence, context)) &&
        !(PARCEL_OR_CAR.containsMatchIn(folded.substring(cue.range)) && !context.words.car)

/** "Departure" and "Arrival" are a parcel's too. */
private fun isAboutGoods(
    sentence: String,
    context: SourceContext,
): Boolean = context.words.goods || speaksOfParcels("${context.subject} $sentence", context.words.ticketed)

/**
 * "Thank you for your booking on" the day the mail arrived dates the booking, not the visit. "Thank
 * you, your table is booked for" that day at an hour names the visit.
 */
private fun DateLine.thanksToday(
    date: WrittenDate,
    sentence: String,
    arrived: LocalDate,
): Boolean =
    THANKS.containsMatchIn(sentence) &&
        date.readings.any {
            (it.year ?: arrived.year) == arrived.year && it.month == arrived.month.ordinal + 1 && it.day == arrived.day
        } &&
        (timeAfter(date.range.last) == null || THANKS_FOR_IT.containsMatchIn(folded.substring(0, date.range.first)))

private val THANKS = wholeWords(listOf("thank you", "thanks", "danke", "vielen dank", "merci", "grazie"))

/** The thanks and the date in one clause. */
private val THANKS_FOR_IT = Regex(THANKS.pattern + """[^,.;:!?]*$""")

/** "Your booking was confirmed on 20 January" dates the confirmation, not the visit. */
private fun DateLine.saysWhenConfirmed(
    cue: Cue,
    date: WrittenDate,
): Boolean {
    if (cue.range.first > date.range.first) return false
    val lead = folded.substring(cue.range.first, date.range.first)
    return CONFIRMED_ON.containsMatchIn(lead) ||
        ("wurde" in lead && CONFIRMED_AFTER.matchesAt(folded, date.range.last + 1))
}

/** Whether "not" stands in the clause right before the phrase. */
private fun DateLine.negated(cue: Cue): Boolean {
    val before = folded.wordsBefore(cue.range.first, NEGATION_REACH)
    return NOT.containsMatchIn(before.takeLastWhile { it !in ",:;." })
}

private fun DateLine.meets(
    cue: Cue,
    date: WrittenDate,
    context: SourceContext,
): Boolean =
    when (cue.need) {
        Need.Nothing -> {
            true
        }

        Need.Asking -> {
            isAsked(cue, context)
        }

        Need.Ask -> {
            isValueLabel(cue.range, date) || isAsked(cue, context)
        }

        Need.Subscription -> {
            context.renews || speaksOfAPlan("${context.subject} ${sentenceText(cue.range)}")
        }

        Need.Bill -> {
            namesABill(cue.range, context) && !TRIAL.containsMatchIn(folded)
        }

        Need.Term -> {
            !namesATerm("${context.subject} ${sentenceText(cue.range)}", context.near)
        }

        Need.Moment -> {
            isStillAhead(cue, date, context)
        }

        Need.Trip -> {
            context.words.trip
        }

        Need.Car -> {
            context.words.car
        }
    }

/** A visit's moment still to come, in a mail that reports no sign-in or payment. */
private fun isStillAhead(
    cue: Cue,
    date: WrittenDate,
    context: SourceContext,
): Boolean =
    !context.words.alerts &&
        !context.words.advert &&
        !CLOSING.containsMatchIn("${context.subject} ${context.near}") &&
        speaksOfAnOccasion(context) &&
        possibleDays(date, context.arrived, cue.kind)?.all { it > context.arrived } == true

private fun DateLine.isAsked(
    cue: Cue,
    context: SourceContext,
): Boolean {
    val around = sentence(cue.range)
    val sentence = folded.substring(around)
    // "Va versata entro …" that opens its paragraph stands for what the subject names.
    val before = if (around.first > 1) sentenceText(around.first - 2..around.first - 2) else context.subject
    return asks(sentence, cue.range.first - around.first, before) &&
        !isAnswered(around, context.below) &&
        !SHUT_UNTIL.containsMatchIn(sentence)
}

/** Whether the phrase at [range] labels [date]: a colon follows it, or the two are all the line says. */
private fun DateLine.isValueLabel(
    range: IntRange,
    date: WrittenDate,
): Boolean = hasColonAfter(range) || (isLabel(range) && folded.substring(date.range.last + 1).none { it.isLetter() })

/** A day something is shut is no day to come. */
private val CLOSING =
    wholeWords(
        listOf("closed", "closure", "closing", "geschlossen", "bleibt zu", "fermée?s?", "fermeture", "chius[oaie]") +
            listOf("chiusura"),
    )

/** "Closed until Friday, please bring nothing": the day something opens again is no deadline. */
private val SHUT_UNTIL =
    Regex(
        """(?<![\p{L}])(?:bleibt|bleiben|is|are|stays?|reste(?:ra)?|resta)(?![\p{L}])(?:[^.!?;]|(?<=\d)\.){0,60}?""" +
            """(?<![\p{L}])(?:geschlossen|closed|fermee?s?|chius[oaie])(?![\p{L}])""",
    )

private val CONFIRMED_ON =
    Regex("""(?<![\p{L}])(?:was|been|ete|stat[ao]) (?:confirmed|confirmee?|confermat[oa]) (?:on|le|il) $""")
private val CONFIRMED_AFTER = foldedRegex(""" (?:um [\d:. ]{1,8}(?:uhr )?)?bestätigt""")

private const val DISCOUNT = "(?:discount|rabatt|remise|réduction|sconto)"

/**
 * A discount that is denied offers nothing, and one that a total comes "after" is already in it.
 * "remise" is no discount at all in "date limite de remise".
 */
private val NOT_AN_OFFER =
    foldedRegex(
        """date limite de remise|(?<![\p{L}])(?:""" +
            """(?:no|without|ohne|kein(?:e[mn]?)?|sans|aucune?|senza|nessun[oa]?) (?:\d{1,2} ?% )?""" +
            """(?:$DISCOUNT|skonto)|""" +
            """(?:after(?: the| your| a)?|après|nach(?: abzug(?: von)?)?|dopo(?: lo| il)?) (?:\d{1,2} ?% )?""" +
            """(?:\p{L}{1,14} )?$DISCOUNT)(?![\p{L}])""",
    )

/**
 * "If your free trial ends on 12 March, contact us" states no end, as "when" it ends does. Only an
 * article or a product's name may stand between "if" and the trial.
 */
private val IF_IT =
    foldedRegex(
        """(?<![\p{L}])(?<!even )(?:if|in case|falls|sofern|si|se)""" +
            """(?: (?:your|the|this|our|deine?|ihre?|die|der|votre|ton|le|la|il|il tuo|il suo|la tua|la sua))?""" +
            """(?: [\p{L}'-]{1,20})? $""",
    )

private val OFFER =
    Regex(
        wholeWords(
            listOf("sales?", "offers?", "deals?", "discounts?", "coupons?", "vouchers?", "promo(?:code)?") +
                listOf("early[ -]?bird", "save", "rabatte?", "rabattcode", "gutschein(?:e|code)?") +
                listOf("(?:sonder)?angebote?", "skonto", "frühbucher(?:rabatt)?", "sparen") +
                listOf("soldes", "promotions?", "remises?", "réductions?") +
                listOf("offert[ae]", "scont[oi]", "saldi", "promozion[ei]") +
                listOf("to extend", "to lock in", "to claim", "to win", "and win", "monate nichts") +
                listOf(
                    "half price",
                    "zum halben preis",
                    "zum preis von (?:einer|einem|eins)",
                    "à moitié prix",
                    "a metà prezzo",
                ),
        ).pattern + """|% ?off(?![\p{L}])|(?<![\p{L}])um sich(?![\p{L}])[^!?]{0,60} zu sichern""",
    )

internal val CANCELLING =
    wholeWords(
        listOf("cancel", "cancellation", "cancelled", "canceled", "kündigen", "kündigung", "stornieren") +
            listOf("stornierung", "annuler", "annulation", "résilier", "résiliation", "disdire", "disdetta") +
            listOf("annullare", "kündigungs\\p{L}{0,12}", "stornierungs\\p{L}{0,12}"),
    )

private const val NEGATION_REACH = 30
private val NOT = Regex("""(?<![\p{L}])(?:not|nicht|pas|non)(?![\p{L}])|n't""")

private val PARCEL_OR_CAR = Regex(PICK_UP_TERMIN)

private val TRIAL = wholeWords(listOf("prova gratuita", "periodo di prova"))
