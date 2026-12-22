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
            stillDue(cue, sentence)
        }

        DateKind.Renewal -> {
            context.renews && !negated(cue)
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

/** Money coming back, a deadline that moved and a "nothing is due" leave the reader no date to keep. */
private fun DateLine.stillDue(
    cue: Cue,
    sentence: String,
): Boolean =
    !isGranted(cue.range) &&
        !MONEY_BACK.containsMatchIn(sentence) &&
        !MOVED.containsMatchIn(sentence) &&
        !NEGATED.containsMatchIn(folded.substring(maxOf(0, cue.range.first - NEGATION_REACH), cue.range.first)) &&
        (PAYS.containsMatchIn(sentence) || !elsewise(sentence))

/** A sentence that speaks of no payment may give a day for a delivery or for cancelling instead. */
private fun elsewise(sentence: String): Boolean =
    DELIVERY.containsMatchIn(sentence) || CANCELLING.containsMatchIn(sentence)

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

        Need.Bill -> {
            (BILL.containsMatchIn(folded) || BILL.containsMatchIn(context.subject)) &&
                !TRIAL.containsMatchIn(folded)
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
                listOf("offert[ae]", "scont[oi]", "saldi", "promozion[ei]"),
        ).pattern + """|% ?off(?![\p{L}])""",
    )

/** Words that show a sentence is about money to pay. */
private val PAYS =
    wholeWords(
        listOf("pay", "pays", "payment", "payable", "paid", "invoice", "bill", "amount", "balance") +
            listOf("\\p{L}{0,12}zahlen", "\\p{L}{0,20}zahlung(?:s\\p{L}{0,12})?", "zahlbar", "\\p{L}{0,20}rechnung") +
            listOf("betrag", "überweisen", "begleichen", "payer", "paiement", "facture", "montant", "régler") +
            listOf("pagare", "pagamento", "pagabile", "fattura", "bolletta", "importo", "rata"),
    )

private val DELIVERY =
    wholeWords(
        listOf("delivery", "delivered", "deliver", "parcel", "package", "shipment", "shipping", "arrive") +
            listOf("arrives", "arrival", "lieferung", "geliefert", "liefern", "zustellung", "zugestellt", "paket") +
            listOf("sendung", "livraison", "livré", "livrée", "colis", "consegna", "consegnato", "pacco") +
            listOf("spedizione"),
    )

internal val CANCELLING =
    wholeWords(
        listOf("cancel", "cancellation", "cancelled", "canceled", "kündigen", "kündigung", "stornieren") +
            listOf("stornierung", "annuler", "annulation", "résilier", "résiliation", "disdire", "disdetta") +
            listOf("annullare", "kündigungs\\p{L}{0,12}", "stornierungs\\p{L}{0,12}"),
    )

/** Money that comes to the reader is not theirs to pay. */
private val MONEY_BACK =
    wholeWords(
        listOf("refund", "refunded", "reimburse", "reimbursement", "we will pay", "we'll pay") +
            listOf("we will transfer", "we'll transfer", "we will send", "we will return", "we'll send") +
            listOf("we pay", "wir zahlen", "\\p{L}{0,12}auszahlung") +
            listOf("\\p{L}{0,12}erstattung", "erstatten", "gutschrift", "wir überweisen", "wir werden überweisen") +
            listOf("remboursement", "rembourserons", "rimborso", "rimborseremo"),
    )

/** The date beside an extended deadline is as often the old one as the new one. */
private val MOVED =
    wholeWords(
        listOf("extended", "extension", "postponed", "moved to", "verlängert", "verschoben", "prolongée?") +
            listOf("prorogée?", "reportée?", "repoussée?", "prorogat[oa]", "rinviat[oa]", "posticipat[oa]"),
    )

/** Right before a phrase these turn it round: "no longer due", "nicht fällig", "nothing is due". */
private val NEGATED =
    Regex(
        """(?<![\p{L}])(?:not|no longer|nothing(?: is)?|no (?:payment|amount)(?: is)?""" +
            """|nicht(?: mehr)?|nichts(?: ist)?|keine? (?:zahlung|betrag)(?: ist)?""" +
            """|pas|plus|non(?: e(?: piu)?)?|nulla e) $""",
    )

private const val NEGATION_REACH = 30
private val NOT = Regex("""(?<![\p{L}])(?:not|nicht|pas|non)(?![\p{L}])|n't""")

private val BILL =
    wholeWords(
        listOf("fattura", "bolletta", "pagamento", "rata", "importo") +
            listOf("factures?", "paiement", "montant", "à payer", "cotisation", "loyer"),
    )
private val TRIAL = wholeWords(listOf("prova gratuita", "periodo di prova"))
