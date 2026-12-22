package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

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
     * Each sentence once, with the place the last line holding it ends at on [page]. A rule that
     * allows a sentence anywhere allows it at its last place, where the most stands above it.
     */
    val sentences: Collection<Placed> by lazy {
        lines
            .runningFold(-1) { end, line -> end + 1 + line.folded.length }
            .drop(1)
            .zip(lines)
            .flatMap { (end, line) -> line.sentences().map { Placed(it, end) } }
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
    val asksForMoney: Boolean get() = asksToPay || figures.any { it.aboveZero }

    /** Whether an amount is called open or due, which a new bill's total alone does not say. */
    val owesAnAmount: Boolean by lazy {
        figures.any { it.aboveZero && isDue(it) } || STILL_OPEN.findAll(numbers).any(::isAboveZero)
    }

    /** A part was paid and a rest is left: "the rest is due on 29 January", or "£64.17 is still open". */
    val leavesARest: Boolean by lazy {
        REST_OPEN.containsMatchIn(page) || STILL_OPEN.findAll(numbers).any(::isAboveZero)
    }

    /*
     * Asked for sentence after sentence, so each is worked out once: a long mail is not read again
     * for every line of it.
     */

    /** The numbers the page gives its bills, each with how often. */
    val numbered: Map<String, Int> by lazy { billNumbersIn(page).groupingBy { it }.eachCount() }

    /** Each sum asked for, with the first place it is asked at. */
    private val owedSums: Map<Long, Int> by lazy {
        figures
            .filter { it.aboveZero }
            .asReversed()
            .associate { cents(it.found.groupValues.last()) to it.place }
    }

    private val lastOwed: Int by lazy { figures.lastOrNull { it.aboveZero }?.place ?: -1 }

    /** Whether [sentence] names a sum that is asked for above it, so it can be that very sum. */
    fun namesTheSumOwed(sentence: Placed): Boolean {
        val above = sentence.end - sentence.words.length
        return SUM_NAMED.findAll(sentence.words).any { named ->
            owedSums[cents(named.value)]?.let { it < above } == true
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
        val paid = PAID.findAll(page).map { cents(it.groupValues.last()) }.toList()
        if (paid.isEmpty() || owesAnAmount || leavesARest) return false
        val total = TOTAL.findAll(page).map { cents(it.groupValues.last()) }.maxOrNull()
        return total != null && total > 0 && total in paid
    }

    /** Whether the mail states a total above zero, as a bill does. */
    fun statesATotal(): Boolean = TOTAL.findAll(page).any(::isAboveZero)

    private fun isDue(figure: Figure): Boolean = DUE_LABEL.matchesAt(page, figure.place)

    private fun isStated(found: MatchResult): Boolean {
        val start = page.lastIndexOf('\n', found.range.first) + 1
        val end = page.indexOf('\n', found.range.last).let { if (it < 0) page.length else it }
        return page.substring(start, end).states(found.range.first - start..found.range.last - start)
    }

    private fun isDenied(place: Int): Boolean =
        DENIAL.containsMatchIn(page.substring(maxOf(0, place - REACH_BACK), place))

    /** "Previous balance", "points balance", and a zero beside what is overdue. */
    private fun isOfSomethingElse(found: MatchResult): Boolean {
        val before = page.substring(maxOf(0, found.range.first - REACH_BACK), found.range.first)
        val zero = found.groupValues.last().none { it in '1'..'9' }
        return NOT_THIS_MONEY.containsMatchIn(before) || (zero && OVERDUE.containsMatchIn(before))
    }
}

/** A sentence of a mail and where its line ends. */
internal class Placed(
    val words: String,
    val end: Int,
)

private class Figure(
    val place: Int,
    val aboveZero: Boolean,
    val found: MatchResult,
)

private fun isAboveZero(found: MatchResult): Boolean = found.groupValues.last().any { it in '1'..'9' }

/**
 * Whether a line such as "Paid on: 10 January" or "Paid with TWINT on 11.01." gives a day that is not
 * ahead of [arrived]. The day alone gives way to any amount called due, since it may be last month's.
 * Named with the way it was paid, it is this mail's unless more is owed further down. The finder is
 * not told the day of arrival, so the reader of a mail asks this.
 */
internal fun saysPaidOn(mail: DateMail): Boolean {
    val lines =
        mail.foldedTexts.indices
            .filter { PAID_LABEL_STEMS.containsMatchIn(mail.foldedTexts[it]) }
            .flatMap { mail.bodies.getOrNull(it).orEmpty() }
            .ofThisBill()
    val money = Money(lines)
    val billed = lines.billedOn(mail.arrived)
    var end = -1
    // The page is searched for money only once a line gives a day something was paid.
    return lines.any { line ->
        end += line.folded.length + 1
        val counts = line.paidDay(mail.arrived)?.let { paid -> billed == null || paid >= billed } == true
        counts && !money.owedAfter(end) && (PAID_WITH.containsMatchIn(line.folded) || !money.owesAnAmount)
    } && !money.asksToPay
}

/** The day a "Paid on" or "Paid with" line gives, when it is not ahead of [arrived]. */
private fun DateLine.paidDay(arrived: LocalDate): LocalDate? {
    val label =
        (PAID_LABEL.find(folded) ?: PAID_WITH.find(folded))?.takeUnless { EARLIER_PAYMENT.containsMatchIn(folded) }
    val date = label?.let { found -> dates.firstOrNull { it.range.first > found.range.last } } ?: return null
    val days = date.readings.map { dateOrNull(it.year ?: arrived.year, it.month, it.day) }
    return days.firstOrNull()?.takeIf { days.all { day -> day != null && day <= arrived } }
}

/** The day the bill itself is dated, when a line labels it. */
private fun List<DateLine>.billedOn(arrived: LocalDate): LocalDate? =
    firstOrNull { BILL_DATE.containsMatchIn(it.folded) }
        ?.dates
        ?.firstOrNull()
        ?.readings
        ?.firstNotNullOfOrNull { dateOrNull(it.year ?: arrived.year, it.month, it.day) }

private val BILL_DATE =
    Regex(
        """^(?:invoice date|bill date|date of (?:this )?invoice|statement date|rechnungsdatum|""" +
            """date (?:de (?:la )?facture|d'emission|de facturation)|data (?:della )?fattura|data di emissione)""",
    )

/** The hundredths of [amount], which is written with two decimals or with none. */
private fun cents(amount: String): Long {
    val digits = amount.filter { it.isDigit() }.take(MAX_DIGITS).toLongOrNull() ?: return 0
    return if (DECIMALS.containsMatchIn(amount)) digits else digits * CENTS
}

private const val MAX_DIGITS = 15
private const val CENTS = 100
private const val REACH_BACK = 24

/** An amount with its currency or two decimals, so that a date or a count is none. */
private const val AMOUNT =
    """(?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?\d[\d.,']{0,14}+|""" +
        """\d[\d.,']{0,14}?(?:[.,]\d{2}(?![\d.,])| ?(?:[$€£]|chf|eur|usd|gbp)))"""

private val SUM_NAMED = Regex(AMOUNT)

private const val BEFORE_AMOUNT = """[ \n]?:?[ \n]?($AMOUNT)"""

private val PAID_LABEL_STEMS = Regex("""paid|bezahlt|paye|regle|pagat""")
private val PAID_LABEL =
    Regex("""^(?:paid on|date paid|paid date|bezahlt am|payee? le|reglee? le|pagat[oa] il)""")
private val PAID_WITH =
    Regex("""^(?:paid|bezahlt|payee?|reglee?|pagat[oa]) (?:with|by|via|using|mit|per|par|con|tramite) """)
private val EARLIER_PAYMENT =
    Regex("""(?<![\p{L}])(?:last|previous|earlier|letzte\p{L}?|vorige\p{L}?|derniere?|precedente?|scors[oa])""")

/** The labels for what is still owed, open or down to zero. */
private const val OWED_LABELS =
    """amount due|balance due|total due|amount to pay|amount outstanding|outstanding balance|amount owing|""" +
        """amount remaining|remaining balance|remaining|left to pay|minimum payment due|new balance|total to pay|""" +
        """please pay|you owe|offener betrag|offener saldo|restbetrag|noch offen|zahlbetrag|noch zu zahlen|""" +
        """zu zahlen(?:der betrag)?|bitte (?:zahlen|überweisen) sie|montant (?:a payer|du)|solde (?:a payer|du)|""" +
        """solde restant du|solde restant|restant du|reste a payer|restano da pagare|resta da pagare(?: il saldo)?|""" +
        """importo (?:residuo|da pagare|dovuto)|saldo residuo|saldo da pagare|da pagare"""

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
    Regex(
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
            """|$AMOUNT(?<![.,]) (?:(?:is|are|ist|sind) )?(?:now )?""" +
            """(?:due|payable|fällig|zahlbar)(?![\p{L}])(?! date)""",
    )

/** "£64.17 is still open": the amount comes first. */
private val STILL_OPEN =
    Regex(
        """($AMOUNT)(?: is| are| remains?)?(?: still)? (?:open|outstanding|owing|to be paid|noch offen|offen|""" +
            """reste(?:nt)? a payer|restent? dus?|(?:ancora )?da pagare)(?![\p{L}])""",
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
