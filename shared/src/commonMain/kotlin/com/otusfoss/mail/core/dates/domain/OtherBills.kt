package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * What a bill says beside itself: the last bill in a block of its own, and a word to those who have
 * paid already. Neither says anything about the bill the mail is for.
 */

/**
 * These lines without the block about an earlier bill: its heading, "Last month" or "Letzte
 * Rechnung: CHF 80.00", and the lines of its payment below. A line that says what is owed, or that
 * comes back to this bill, ends the block.
 */
internal fun List<DateLine>.ofThisBill(): List<DateLine> {
    val earlier =
        indices
            .filter { EARLIER_HEADING.matches(get(it).folded) }
            .flatMap { heading ->
                val below = (heading + 1..heading + BLOCK_LINES).takeWhile { getOrNull(it)?.tellsOfAPayment() == true }
                listOf(heading) + below
            }.toSet()
    return filterIndexed { at, _ -> at !in earlier }
}

private fun DateLine.tellsOfAPayment(): Boolean =
    OF_A_PAYMENT.containsMatchIn(folded) && !STILL_OWED.containsMatchIn(folded)

/**
 * These sentences without the one that answers a question about having paid: "Already paid? Then
 * there's nothing to pay" holds only for a reader who has.
 */
internal fun List<Placed>.withoutAnswers(): List<Placed> =
    filterIndexed { at, _ -> at == 0 || !asksWhetherPaid(get(at - 1).words) }

private fun asksWhetherPaid(sentence: String): Boolean = sentence.endsWith('?') && PAID_ASKED.containsMatchIn(sentence)

private const val BLOCK_LINES = 3

private const val EARLIER_WORD =
    """(?:last|previous|prior|letzte[mnrs]?|vorherige[mnrs]?|vorige[mnrs]?|derniere?|precedente?|ultim[oa]|scors[oa])"""

private const val TOLD_OF =
    """(?:month|bill|invoice|statement|payment|period|monat|rechnung|zahlung|abrechnung|mois|facture|""" +
        """paiement|releve|periode|mese|fattura|bolletta|pagamento|periodo)"""

/** A heading or a label, and no sentence: "Last month's payment has arrived" heads nothing. */
private val EARLIER_HEADING =
    Regex("""[ *•|-]{0,3}(?:your |ihre |votre |la )?(?:$EARLIER_WORD $TOLD_OF|$TOLD_OF $EARLIER_WORD)(?: ?:.*)?""")

private val OF_A_PAYMENT =
    Regex(
        """^[ *•|-]{0,3}(?:paid|date|amount|total|balance|payment|status|bezahlt|zahlung|betrag|saldo|""" +
            """payee?|reglee?|montant|paiement|statut|pagat[oa]|importo|pagamento|stato|totale)(?![\p{L}])""",
    )

private val STILL_OWED = foldedRegex("""due|payable|outstanding|zahlbar|fällig|offen|a payer|echeance|scad|da pagare""")

private val PAID_ASKED =
    foldedRegex(
        """(?<![\p{L}])(?:paid|settled|bezahlt|beglichen|überwiesen|paye|regle|acquitte|pagato|saldato|versato)""" +
            """(?![\p{L}])""",
    )
