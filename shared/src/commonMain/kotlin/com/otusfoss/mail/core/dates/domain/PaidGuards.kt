package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the mail says its bill is paid. Reminders and stock sentences speak of payments too, so in
 * a body only a sentence about this bill counts while a due date lies [dueAhead]. The folded subject
 * [title] counts with any word for paid, and with a payment that someone got.
 */
internal fun saysPaid(
    title: String,
    sentences: List<String>,
    dueAhead: Boolean,
): Boolean =
    RECEIPT.containsMatchIn(title) ||
        confirmsPayment(title) ||
        says(title, PAID_WORDS) ||
        says(title, THIS_BILL_PAID) ||
        sentences.any { says(it, THIS_BILL_PAID) || (!dueAhead && says(it, PAID_WORDS)) }

/** A reminder's "if you have already paid" says nothing, and neither does "has not been paid". */
private fun says(
    sentence: String,
    paid: Regex,
): Boolean =
    !IN_CASE.containsMatchIn(sentence) &&
        paid.findAll(sentence).any { found ->
            !NEGATION.containsMatchIn(sentence.substring(maxOf(0, found.range.first - REACH), found.range.first))
        }

/** "Thanks for your payment", "Invoice 5512 - PAID", and no reminder that thanks in advance. */
private fun confirmsPayment(title: String): Boolean =
    !ASKS_STILL.containsMatchIn(title) &&
        !NEGATION.containsMatchIn(title) &&
        (PAID_ALONE.containsMatchIn(title) || (PAYMENT.containsMatchIn(title) && GOT.containsMatchIn(title)))

private val PAYMENT = wholeWords(listOf("\\p{L}{0,12}zahlung", "payment", "paiement", "règlement", "pagamento"))

private val GOT =
    wholeWords(
        listOf("received", "successful", "confirmed", "completed?", "thanks", "thank you", "danke", "vielen dank") +
            listOf("eingegangen", "erhalten", "reçu", "merci", "ricevuto", "grazie"),
    )

private val PAID_ALONE =
    Regex("""(?<!to be )(?<!to get )(?<![\p{L}])(?:paid|bezahlt|payee?|pagat[ao])(?![\p{L}])""")

/** A subject with one of these still wants something. */
private val ASKS_STILL =
    wholeWords(
        listOf("due", "reminder", "overdue", "outstanding", "required", "needed", "failed", "declined", "get paid") +
            listOf("mahnung", "\\p{L}{0,12}erinnerung", "fällig", "offene?", "rappel", "scadenza", "sollecito"),
    )

private const val REACH = 30

/** Zero beside a label for what is owed; a balance brought forward or an opening one says nothing. */
private const val NOTHING_OWED =
    """(?<!previous )(?<!opening )(?<![\p{L}])(?:new balance|balance due|balance|amount due|total due|""" +
        """offener betrag|rechnungsbetrag|zu zahlen|montant a payer|solde|importo da pagare|saldo)""" +
        """ ?:? ?(?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?)?0(?:[.,]00)?(?![\d.,])"""

private val THIS_BILL_PAID =
    Regex(
        wholeWords(
            listOf("(?:this|your) (?:invoice|bill)(?: of [^ ]{1,12})? (?:has(?: already| now)? been|is|was) paid") +
                listOf("(?:this|your) (?:invoice|bill) (?:has(?: now)? been|is|was) \\p{L}{1,12} paid") +
                listOf("invoice paid(?! on| after| late| by| within)", "nothing (?:for you )?to pay") +
                listOf("(?:haben sie|sie haben) bereits(?: (?:per|mit) \\p{L}{1,12})? bezahlt") +
                listOf("ihre zahlung ist bei uns eingegangen", "abbiamo ricevuto il (?:tuo |suo )?pagamento") +
                listOf("(?:ihre|diese) rechnung (?:wurde|ist)(?: \\p{L}{1,12}){0,2} bezahlt") +
                listOf("(?:cette|votre) facture (?:a été|est)(?: \\p{L}{1,12})? (?:payée|réglée|acquittée)") +
                listOf("facture (?:payée|acquittée)", "fattura pagata", "betrag dankend erhalten") +
                listOf("la (?:bolletta|fattura) è(?: stata)? (?:già )?pagata") +
                listOf("(?:questa|la tua|la sua|la vostra) fattura (?:è(?: stata)? )?(?:già )?pagata"),
        ).pattern +
            """|(?<![\p{L}])(?:status|stato|statut) ?:? ?(?:paid|bezahlt|payee?|pagat[oa])(?![\p{L}])""" +
            "|$NOTHING_OWED",
    )

private val PAID_WORDS =
    wholeWords(
        listOf("has been paid", "was paid", "paid on", "paid in full", "payment received") +
            listOf("we received your payment", "we have received your payment", "thank you for your payment") +
            listOf("wurde bezahlt", "ist bezahlt", "bezahlt am", "zahlung erhalten", "zahlungseingang") +
            listOf("zahlungsbestätigung", "vielen dank für ihre zahlung", "quittung", "dankend erhalten") +
            listOf("a été payée?", "paiement reçu", "confirmation de paiement", "merci pour votre paiement") +
            listOf("è stat[ao] pagat[ao]", "pagamento ricevuto", "conferma di pagamento", "ricevuta di pagamento"),
    )

private val RECEIPT =
    wholeWords(
        listOf("receipt", "payment confirmation", "zahlungsbestätigung", "quittung", "confirmation de paiement") +
            listOf("conferma di pagamento", "ricevuta di pagamento"),
    )

private val NEGATION =
    Regex("""(?<![\p{L}])(?:no|not|kein\p{L}{0,2}|nicht|pas|aucune?|non|nessun[oa]?|never)(?![\p{L}])|n't""")
