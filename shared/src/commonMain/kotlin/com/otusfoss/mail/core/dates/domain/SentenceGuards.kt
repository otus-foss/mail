package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/** Whether [sentence], around [cue] and its date, lets the phrase say what it says. */
internal fun DateLine.allows(
    cue: Cue,
    date: WrittenDate,
    sentence: String,
    context: SourceContext,
): Boolean {
    val offers = OFFER.containsMatchIn(sentence.replace(HANDING_IN, " "))
    if (offers || !meets(cue, date, context)) return false
    return when (cue.kind) {
        DateKind.Due -> {
            stillDue(cue, date, sentence, context)
        }

        DateKind.Renewal -> {
            !negated(cue)
        }

        DateKind.TrialEnd -> {
            !negated(cue)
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
        !(cue.stay && speaksOfParcels("${context.subject} $sentence"))

/** "Thank you for your booking on" the day the mail arrived dates the booking, not the visit. */
private fun thanksToday(
    date: WrittenDate,
    sentence: String,
    arrived: LocalDate,
): Boolean =
    THANKS.containsMatchIn(sentence) &&
        date.readings.any { it.month == arrived.month.ordinal + 1 && it.day == arrived.day }

private val THANKS = wholeWords(listOf("thank you", "thanks", "danke", "vielen dank", "merci", "grazie"))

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
    val before = folded.substring(maxOf(0, cue.range.first - NEGATION_REACH), cue.range.first)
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
            isAsked(cue)
        }

        Need.Ask -> {
            isValueLabel(cue.range, date) || isAsked(cue)
        }

        Need.Subscription -> {
            context.renews || speaksOfAPlan("${context.subject} ${sentenceText(cue.range)}")
        }

        Need.Bill -> {
            namesABill(cue.range, context) && !TRIAL.containsMatchIn(folded)
        }
    }

private fun DateLine.isAsked(cue: Cue): Boolean {
    val around = sentence(cue.range)
    return asks(folded.substring(around), cue.range.first - around.first)
}

/** Whether the phrase at [range] labels [date]: a colon follows it, or the two are all the line says. */
private fun DateLine.isValueLabel(
    range: IntRange,
    date: WrittenDate,
): Boolean = hasColonAfter(range) || (isLabel(range) && folded.substring(date.range.last + 1).none { it.isLetter() })

private val CONFIRMED_ON =
    Regex("""(?<![\p{L}])(?:was|been|ete|stat[ao]) (?:confirmed|confirmee?|confermat[oa]) (?:on|le|il) $""")
private val CONFIRMED_AFTER = Regex(""" (?:um [\d:. ]{1,8}(?:uhr )?)?bestatigt""")

/** "remise" is a discount, but not here. */
private const val HANDING_IN = "date limite de remise"

private val OFFER =
    Regex(
        wholeWords(
            listOf("sales?", "offers?", "deals?", "discounts?", "coupons?", "vouchers?", "promo(?:code)?") +
                listOf("early[ -]?bird", "save", "rabatte?", "rabattcode", "gutschein(?:e|code)?") +
                listOf("(?:sonder)?angebote?", "skonto", "frühbucher(?:rabatt)?", "sparen") +
                listOf("soldes", "promotions?", "remises?", "réductions?") +
                listOf("offert[ae]", "scont[oi]", "saldi", "promozion[ei]") +
                listOf("to extend", "to lock in", "to claim", "to win", "monate nichts"),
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

private val TRIAL = wholeWords(listOf("prova gratuita", "periodo di prova"))
