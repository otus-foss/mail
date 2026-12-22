package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the mail says its bill is paid. Reminders and stock sentences speak of payments too, so in
 * a body only a sentence about this bill counts while a due date lies [dueAhead]. The folded subject
 * [title] counts with any word for paid.
 */
internal fun saysPaid(
    title: String,
    sentences: List<String>,
    dueAhead: Boolean,
): Boolean =
    RECEIPT.containsMatchIn(title) ||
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

private const val REACH = 30

private val THIS_BILL_PAID =
    Regex(
        wholeWords(
            listOf("(?:this|your) (?:invoice|bill) (?:has(?: now)? been|is|was)(?: \\p{L}{1,12})? paid") +
                listOf("(?:ihre|diese) rechnung (?:wurde|ist)(?: \\p{L}{1,12}){0,2} bezahlt") +
                listOf("(?:cette|votre) facture (?:a été|est)(?: \\p{L}{1,12})? (?:payée|réglée|acquittée)") +
                listOf("facture (?:payée|acquittée)", "fattura pagata", "betrag dankend erhalten") +
                listOf("la (?:bolletta|fattura) è(?: stata)? (?:già )?pagata") +
                listOf("(?:questa|la tua|la sua|la vostra) fattura (?:è(?: stata)? )?(?:già )?pagata"),
        ).pattern +
            """|(?<![\p{L}])(?:status|stato|statut) ?: ?(?:paid|bezahlt|payee|pagat[oa])(?![\p{L}])""" +
            """|(?<![\p{L}])balance due ?: ?(?:[$€£]|chf|eur|usd|gbp)? ?0(?:[.,]00)?(?![\d.,])""",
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
