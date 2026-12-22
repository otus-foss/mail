package com.otusfoss.mail.core.dates.domain

/**
 * Whether an amount above zero stands beside a label for what is still owed on [page], which is all
 * the mail's lines, folded and joined.
 */
internal fun statesAnOpenAmount(page: String): Boolean =
    OPEN.findAll(page).any { found -> found.groupValues.last().any { it in '1'..'9' } }

/** Whether the amount the mail says was paid is its total. */
internal fun paidItsTotal(page: String): Boolean {
    val paid = PAID.findAll(page).map { cents(it.groupValues.last()) }.toList()
    if (paid.isEmpty()) return false
    val total = TOTAL.findAll(page).map { cents(it.groupValues.last()) }.maxOrNull()
    return total != null && total > 0 && total in paid
}

/** The hundredths of [amount], which is written with two decimals or with none. */
private fun cents(amount: String): Long {
    val digits = amount.filter { it.isDigit() }.take(MAX_DIGITS).toLongOrNull() ?: return 0
    return if (DECIMALS.containsMatchIn(amount)) digits else digits * CENTS
}

private const val MAX_DIGITS = 15
private const val CENTS = 100

/** An amount with its currency or two decimals, so that a date or a count is none. */
private const val AMOUNT =
    """((?:[$€£]|chf|eur|usd|gbp|fr\.) ?\d[\d.,']{0,14}+|""" +
        """\d[\d.,']{0,14}?(?:[.,]\d{2}(?![\d.,])| ?(?:[$€£]|chf|eur|usd|gbp)))"""

private const val BEFORE_AMOUNT = """ ?:? ?$AMOUNT"""

private val OPEN =
    Regex(
        """(?<!previous )(?<!opening )(?<![\p{L}])(?:amount due|balance due|total due|amount to pay|""" +
            """amount outstanding|outstanding balance|offener betrag|noch offen|zahlbetrag|""" +
            """zu zahlen(?:der betrag)?|montant (?:a payer|du)|solde (?:a payer|du)|reste a payer|""" +
            """importo (?:da pagare|dovuto)|saldo da pagare|da pagare)$BEFORE_AMOUNT""",
    )

private val PAID =
    Regex(
        """(?<![\p{L}])(?:amount paid|total paid|bezahlt(?:er betrag)?|montant paye|""" +
            """importo pagato)$BEFORE_AMOUNT""",
    )

private val TOTAL =
    Regex(
        """(?<![\p{L}-])(?<!sub )(?:grand total|invoice total|total amount|total ttc|montant total|""" +
            """importo totale|gesamtbetrag|rechnungsbetrag|gesamt|summe|totale|total)$BEFORE_AMOUNT""",
    )

private val DECIMALS = Regex("""[.,]\d{2}(?!\d)""")
