package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsBefore

/**
 * What a mail says about money: what is owed now, whether the reader is asked to pay it, and whether
 * nothing is left of it. A figure of an earlier bill, of points or of a gift card is none of these.
 * The order matters, since a zero or a payment before what is owed now is last month's.
 */
internal class Money(
    all: List<DateLine>,
) {
    private val lines = all.ofThisBill()

    /** All folded lines, one below the other. */
    val page = lines.joinToString("\n") { it.folded }

    /**
     * Each sentence once, with the last place it ends at on [page]. A rule that allows a sentence
     * anywhere allows it at its last place, where the most stands above it.
     */
    val sentences: Collection<Placed> by lazy {
        lines
            .runningFold(0) { start, line -> start + line.folded.length + 1 }
            .zip(lines)
            .flatMap { (start, line) -> line.placedSentences(start) }
            .withoutAnswers()
            .associateBy { it.words }
            .values
    }

    /** Every amount has a digit, so a page without one is not searched for amounts. */
    private val numbers by lazy { page.takeIf { text -> text.any(Char::isDigit) }.orEmpty() }

    private val figures by lazy {
        FIGURE
            .findAll(numbers)
            .filterNot { isOfSomethingElse(it) }
            .map { found -> Figure(found.range.first, found.groupValues.last().any { it in '1'..'9' }, found) }
            .toList()
    }

    /** Whether the reader is told to pay, and not that there is no need to. */
    val asksToPay: Boolean by lazy { REQUEST.findAll(page).any { !isDenied(it.range.first) } }

    /** An amount above zero beside a label for what is owed or for a new bill, or a request to pay. */
    val asksForMoney: Boolean get() = asksToPay || asksForASum

    val asksForASum: Boolean get() = figures.any { it.aboveZero }

    /** Whether an amount is called open or due, which a new bill's total alone does not say. */
    val owesAnAmount: Boolean by lazy {
        figures.any { it.aboveZero && isDue(it) } || STILL_OPEN.findAll(numbers).any(::isAboveZero)
    }

    /**
     * A part was paid and a rest is left: "the rest is due on 29 January", "£64.17 is still open",
     * "remaining balance: £64.17", or a payment that was £20 short.
     */
    val leavesARest: Boolean by lazy {
        REST_OPEN.containsMatchIn(page) ||
            STILL_OPEN.findAll(numbers).any(::isAboveZero) ||
            figures.any { it.aboveZero && REST_LABEL.matchesAt(page, it.place) } ||
            sentences.any { saysThePaymentIsWrong(it.words) }
    }

    /*
     * Asked for sentence after sentence, so each is worked out once: a long mail is not read again
     * for every line of it.
     */

    /** The numbers the page gives its bills, each with how often. */
    val numbered: Map<String, Int> by lazy { billNumbersIn(page).groupingBy { it }.eachCount() }

    /** Each sum asked for, by its hundredths, with the first place each currency of it is asked at. */
    private val owedSums: Map<Long, Map<String?, Int>> by lazy {
        figures
            .filter { it.aboveZero }
            .asReversed()
            .groupBy { cents(it.found.groupValues.last()) }
            .mapValues { (_, same) -> same.associate { currencyOf(it.found.groupValues.last()) to it.place } }
    }

    private val lastOwed: Int by lazy { figures.lastOrNull { it.aboveZero }?.place ?: -1 }

    /** Whether [sentence] names a sum that is asked for above it, so it can be that very sum. */
    fun namesTheSumOwed(sentence: Placed): Boolean {
        val above = sentence.end - sentence.words.length
        return SUM_NAMED.findAll(sentence.words).any { named ->
            val currency = currencyOf(named.value)
            owedSums[cents(named.value)].orEmpty().any { (owed, place) -> place < above && agree(owed, currency) }
        }
    }

    /** Whether an amount is owed after [place], so that what stands there is about an earlier bill. */
    fun owedAfter(place: Int): Boolean = lastOwed > place

    /**
     * An owed amount of zero with nothing owed after it, stated and not supposed. A bare balance of zero
     * gives way to any amount called due.
     */
    fun nothingLeft(): Boolean =
        !leavesARest &&
            figures.any {
                !it.aboveZero && !owedAfter(it.place) && (isDue(it) || !owesAnAmount) && isStated(it.found)
            }

    /** Whether the amount the mail says was paid is its total. */
    fun paidItsTotal(): Boolean {
        val paid =
            PAID
                .findAll(page)
                .filterNot { isDenied(it.range.first) }
                .map { it.groupValues.last() }
                .toList()
        if (paid.isEmpty() || owesAnAmount || leavesARest) return false
        val total = TOTAL.findAll(page).map { it.groupValues.last() }.maxByOrNull(::cents)
        return total != null && cents(total) > 0 &&
            paid.any { cents(it) == cents(total) && agree(currencyOf(it), currencyOf(total)) }
    }

    /** Whether the mail states a total above zero, as a bill does. */
    fun statesATotal(): Boolean = TOTAL.findAll(page).any(::isAboveZero)

    private fun isDue(figure: Figure): Boolean = DUE_LABEL.matchesAt(page, figure.place)

    private fun isStated(found: MatchResult): Boolean {
        val start = page.lastIndexOf('\n', found.range.first) + 1
        val end = page.indexOf('\n', found.range.last).let { if (it < 0) page.length else it }
        return page.substring(start, end).states(found.range.first - start..found.range.last - start)
    }

    private fun isDenied(place: Int): Boolean = DENIAL.containsMatchIn(page.wordsBefore(place, REACH_BACK))

    /** "Previous balance", "points balance", and a zero beside what is overdue. */
    private fun isOfSomethingElse(found: MatchResult): Boolean {
        val before = page.wordsBefore(found.range.first, REACH_BACK)
        val zero = found.groupValues.last().none { it in '1'..'9' }
        return NOT_THIS_MONEY.containsMatchIn(before) || (zero && OVERDUE.containsMatchIn(before))
    }
}

/** A sentence of a mail and where it ends. */
internal class Placed(
    val words: String,
    val end: Int,
)

/** The sentences of this line, which starts at [start] on its page. */
private fun DateLine.placedSentences(start: Int): List<Placed> {
    var from = 0
    return sentences().map { words ->
        from = maxOf(from, folded.indexOf(words, from) + words.length)
        Placed(words, start + from)
    }
}

private class Figure(
    val place: Int,
    val aboveZero: Boolean,
    val found: MatchResult,
)

private fun isAboveZero(found: MatchResult): Boolean = found.groupValues.last().any { it in '1'..'9' }

/** The hundredths of [amount], which is written with two decimals or with none. */
private fun cents(amount: String): Long {
    val digits = amount.filter { it.isDigit() }.take(MAX_DIGITS).toLongOrNull() ?: return 0
    return if (DECIMALS.containsMatchIn(amount)) digits else digits * CENTS
}

/** The currency [amount] is written in, by its symbol or code, or null when it names none. */
private fun currencyOf(amount: String): String? = CURRENCY.find(amount)?.value?.let { SYMBOLS[it] ?: it }

/** A sum that names no currency can be in any. */
private fun agree(
    one: String?,
    other: String?,
): Boolean = one == null || other == null || one == other

private val CURRENCY = Regex("""[$€£]|chf|eur|usd|gbp|fr\.""")
private val SYMBOLS = mapOf("$" to "usd", "€" to "eur", "£" to "gbp", "fr." to "chf")

private const val MAX_DIGITS = 15
private const val CENTS = 100
private const val REACH_BACK = 24

/** "1 250": a space between the thousands, for as many as a sum has digits, so a row of numbers is quick. */
private const val SPACED = """(?<!\d)\d{1,3}(?: \d{3}){1,4}"""

/** An amount with its currency or two decimals, so that a date or a count is none. */
private const val AMOUNT =
    """(?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?(?:$SPACED(?:[.,]\d{2})?(?!\d)|\d[\d.,']{0,14}+)|""" +
        """(?:$SPACED|\d[\d.,']{0,14}?)(?:[.,]\d{2}(?![\d.,])(?: ?(?:[$€£]|(?:chf|eur|usd|gbp)(?![\p{L}])))?|""" +
        """ ?(?:[$€£]|chf|eur|usd|gbp)))"""

internal val SUM_NAMED = Regex(AMOUNT)

private const val BEFORE_AMOUNT = """[ \n]?:?[ \n]?($AMOUNT)"""

/** The labels for what is left of a sum when a part of it is paid. */
private const val REST_LABELS =
    """amount remaining|remaining balance|remaining|left to pay|restbetrag|noch offen|noch zu zahlen|""" +
        """solde restant du|solde restant|restant du|reste a payer|restano da pagare|resta da pagare(?: il saldo)?|""" +
        """importo residuo|saldo residuo|""" +
        """you still owe(?: us)?|sie schulden(?: uns)? noch|du schuldest(?: uns)? noch|vous (?:nous )?devez encore|""" +
        """deve ancora"""

/** The labels for what is still owed, open or down to zero. */
private const val OWED_LABELS =
    """amount due|balance due|total due|amount to pay|amount outstanding|outstanding balance|amount owing|""" +
        """minimum payment due|new balance|total to pay|please pay|you owe|offener betrag|offener saldo|""" +
        """$REST_LABELS|zahlbetrag|zu zahlen(?:der betrag)?|bitte (?:zahlen|überweisen) sie|""" +
        """montant (?:a payer|du)|solde (?:a payer|du)|importo (?:da pagare|dovuto)|saldo da pagare|da pagare"""

/** The labels for what a new bill comes to. */
private const val CHARGE_LABELS =
    """rechnungsbetrag|aktueller betrag|aktuelle rechnung|neue rechnung|neuer betrag|neue belastungen|""" +
        """neue kosten|nouveaux debits|nuovi importi|new charges|""" +
        """current charges|current bill|new bill|this month(?:'s (?:bill|charges))?|this bill|this invoice|""" +
        """montant de (?:cette|la|votre) facture|nouvelle facture|nouveaux frais|nuova (?:fattura|bolletta)|""" +
        """importo (?:di questa|della) (?:fattura|bolletta)|nuovi addebiti"""

private const val BARE_LABELS = """balance|solde|saldo"""

private val FIGURE =
    foldedRegex(
        """(?<![\p{L}])(?:$OWED_LABELS|$CHARGE_LABELS|$BARE_LABELS)""" +
            """(?: (?:\([^)\n]{0,20}\)|by [^:\n]{1,20}(?=:)|is|of))?""" +
            """[ \n]?:?[ \n]?($AMOUNT|0(?:[.,](?:00|-))?(?![\d.,]))""",
    )

private val DUE_LABEL = foldedRegex(OWED_LABELS)
private val REST_LABEL = foldedRegex(REST_LABELS)

private val NOT_THIS_MONEY =
    Regex(
        """(?<![\p{L}])(?:previous|prior|last|opening|old|earlier|ancien|precedent|dernier|alte[rnsm]?|""" +
            """letzte[rnsm]?|vorherige[rnsm]?|vorige[rnsm]?|bisherige[rnsm]?|points?|loyalty|rewards?|miles|""" +
            """punkte\p{L}{0,12}|bonus\p{L}{0,12}|treue\p{L}{0,12}|gift ?card|guthaben|credit|prepaid|voucher|""" +
            """carte cadeau|buono|fidelite|fedelta)[ -]?$""",
    )

private val OVERDUE = Regex("""(?<![\p{L}])(?:past due|overdue) $""")

private val DENIAL = Regex("""(?<![\p{L}])(?:no need|not|nothing|nicht|keine?|pas|non)(?![\p{L}])[^.,;:!?\n]*$""")

private val REQUEST =
    foldedRegex(
        wholeWords(
            listOf("please (?:pay|settle|transfer)", "kindly (?:pay|settle)", "remains? to be paid") +
                listOf("(?:pay|payable) (?:by|before|no later than)", "bitte (?:zahlen|bezahlen)") +
                listOf("bitte (?:überweisen|begleichen)", "(?:überweisen|zahlen|begleichen) sie") +
                listOf("veuillez (?:régler|payer|verser)") +
                listOf("merci de (?:régler|payer|verser)", "à (?:payer|régler) (?:avant|au plus tard|d'ici)") +
                listOf("la preghiamo di (?:pagare|saldare|versare|effettuare)") +
                listOf("si prega di (?:pagare|saldare|versare)", "(?:pagare|saldare) entro", "resta da pagare") +
                listOf("$BILL_NOUN(?: [^ .\\n]{1,20}){0,2} (?:is|ist|est|è) (?:now )?(?:due|overdue|fällig)"),
        ).pattern +
            """|$AMOUNT(?<![.,]) (?:ist|wird) am [^\n!?]{0,40}?(?<![\p{L}])fällig(?![\p{L}])(?! gewesen)""" +
            """|$AMOUNT(?<![.,]) (?:(?:is|are|ist|sind) )?(?:now )?""" +
            """(?:due|payable|fällig|zahlbar)(?![\p{L}])(?! date)""",
    )

/** "£64.17 is still open": the amount comes first. */
private val STILL_OPEN =
    Regex(
        """($AMOUNT)(?: is| are| remains?)?(?: still)? (?:open|outstanding|owing|to be paid|left to pay|noch offen|""" +
            """offen|reste(?:nt)? a payer|restent? dus?|(?:ancora )?da pagare|short|zu wenig)(?![\p{L}])""",
    )

private val REST_OPEN =
    wholeWords(
        listOf("(?:the rest|the remainder) is (?:still )?(?:due|open|outstanding|payable)", "remainder is due") +
            listOf("(?:der )?rest ist (?:noch )?(?:offen|fällig)", "le reste (?:est )?(?:dû|à payer|reste dû)") +
            listOf("il resto (?:è )?(?:da pagare|dovuto)", "il saldo restante", "resta da pagare il saldo"),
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
