package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/**
 * Whether an amount above zero is still owed on [page], which is all the mail's lines, folded and
 * joined: beside a label for what is owed, or called open in so many words.
 */
internal fun statesAnOpenAmount(page: String): Boolean =
    sequenceOf(OPEN, STILL_OPEN)
        .flatMap { it.findAll(page) }
        .any(::isAboveZero)

private fun isAboveZero(found: MatchResult): Boolean = found.groupValues.last().any { it in '1'..'9' }

/** Whether [page] says that nothing is left of what was owed. An old balance of zero says nothing. */
internal fun owesNothing(page: String): Boolean = NOTHING_OWED.containsMatchIn(page)

/** A part was paid and a rest is left: "the rest is due on 29 January", or "£64.17 is still open". */
internal fun leavesARest(page: String): Boolean =
    REST_OPEN.containsMatchIn(page) || STILL_OPEN.findAll(page).any(::isAboveZero)

/**
 * Whether a label such as "Paid on: 10 January" gives a day that is not ahead of [arrived], while no
 * amount is open. The finder is not told the day of arrival, so the reader of a mail asks this.
 */
internal fun saysPaidOn(
    texts: List<String>,
    arrived: LocalDate,
): Boolean {
    val lines = texts.filter { PAID_LABEL_STEMS.containsMatchIn(it.partRead().folded()) }.flatMap(::dateLines)
    return lines.any { it.isPaidDay(arrived) } && !statesAnOpenAmount(lines.joinToString(" ") { it.folded })
}

private fun DateLine.isPaidDay(arrived: LocalDate): Boolean {
    val label = PAID_LABEL.find(folded)
    val date = label?.let { found -> dates.firstOrNull { it.range.first - found.range.last in 1..LABEL_GAP } }
    return date?.readings?.all { reading ->
        dateOrNull(reading.year ?: arrived.year, reading.month, reading.day)?.let { it <= arrived } == true
    } == true
}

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

private val PAID_LABEL_STEMS = Regex("""paid|bezahlt|payee le|reglee le|pagata il""")
private val PAID_LABEL =
    Regex("""^(?:paid on|date paid|paid date|bezahlt am|payee le|reglee le|pagata il) ?:? ?""")
private const val LABEL_GAP = 3

private val OPEN =
    Regex(
        """(?<!previous )(?<!opening )(?<![\p{L}])(?:amount due|balance due|total due|amount to pay|""" +
            """amount outstanding|outstanding balance|amount remaining|remaining balance|remaining|""" +
            """left to pay|minimum payment due|new balance|please pay|offener betrag|restbetrag|noch offen|""" +
            """zahlbetrag|zu zahlen(?:der betrag)?|bitte (?:zahlen|uberweisen) sie|montant (?:a payer|du)|""" +
            """solde (?:a payer|du)|reste a payer|restano da pagare|importo (?:residuo|da pagare|dovuto)|""" +
            """saldo da pagare|da pagare)$BEFORE_AMOUNT""",
    )

/** "£64.17 is still open": the amount comes first. */
private val STILL_OPEN =
    Regex(
        AMOUNT +
            """(?: is| are| remains?)?(?: still)? (?:open|outstanding|owing|to be paid|noch offen|offen|""" +
            """reste(?:nt)? a payer|restent? dus?|(?:ancora )?da pagare)(?![\p{L}])""",
    )

/** Zero beside a label for what is owed; a balance brought forward, past or opening says nothing. */
private val NOTHING_OWED =
    Regex(
        """(?<!previous )(?<!past due )(?<!overdue )(?<!opening )(?<!ancien )(?<![\p{L}])""" +
            """(?:new balance|balance due|balance|amount due|total due|amount remaining|remaining balance|""" +
            """remaining|left to pay|offener betrag|restbetrag|noch offen|rechnungsbetrag|zu zahlen|""" +
            """montant a payer|reste a payer|solde|importo da pagare|importo residuo|restano da pagare|saldo)""" +
            """ ?:? ?(?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?)?0(?:[.,](?:00|-))?(?![\d.,])""",
    )

private val REST_OPEN =
    wholeWords(
        listOf("(?:the rest|the remainder) is (?:still )?(?:due|open|outstanding|payable)", "remainder is due") +
            listOf("(?:der )?rest ist (?:noch )?(?:offen|fällig)", "le reste (?:est )?(?:dû|à payer|reste dû)") +
            listOf("il resto (?:è )?(?:da pagare|dovuto)", "il saldo restante"),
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
