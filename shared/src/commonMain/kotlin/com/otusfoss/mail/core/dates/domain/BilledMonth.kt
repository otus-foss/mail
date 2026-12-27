package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "Prämienrechnung Mai 2027", "your April payment": the month a bill or a payment is for. Its due day
 * may well stand in another month, so thanks for April's payment are held against this and not that.
 */

/**
 * The one month that a bill is for, by its folded [subject], else by its [sentences]; null for none or
 * several. A sentence that thanks for a payment tells of the bill before.
 */
internal fun billedMonth(
    subject: String,
    sentences: List<String>,
): Int? = theOneMonth(listOf(subject)) ?: toldMonth(sentences.filterNot(ARRIVED::containsMatchIn))

/**
 * The one month that a payment is for: the text names it in a sentence about paying or in the next one,
 * else the [subject] does. A reply keeps the subject of the bill it answers, so there the text goes first.
 */
internal fun paidMonth(
    subject: String,
    sentences: List<String>,
): Int? =
    toldMonth(
        sentences.filterIndexed { at, sentence ->
            PAYING.containsMatchIn(sentence) || (at > 0 && PAYING.containsMatchIn(sentences[at - 1]))
        },
    ) ?: theOneMonth(listOf(subject))

/** Whether [month] is one of the half year before [other]. Thanks that name a later one tell of the next bill. */
internal fun isAnEarlierMonth(
    month: Int,
    other: Int,
): Boolean = (other - month).mod(MONTHS_A_YEAR) in 1..MONTHS_A_YEAR / 2

private const val MONTHS_A_YEAR = 12

private fun toldMonth(sentences: List<String>): Int? =
    theOneMonth(sentences.filterNot { isOfAnotherBill(it) || holdsABillAlready(it) })

/** An attached receipt is of the payment itself, so its sentence still names the month paid. */
private fun isOfAnotherBill(sentence: String): Boolean =
    NEXT_BILL.containsMatchIn(sentence) ||
        (ATTACHED.containsMatchIn(sentence) && !A_RECEIPT.containsMatchIn(sentence))

/** "You already have the May invoice", and not "we have already received your April payment". */
private fun holdsABillAlready(sentence: String): Boolean =
    ALREADY.containsMatchIn(sentence) && !A_PAYMENT.containsMatchIn(sentence)

private fun theOneMonth(texts: List<String>): Int? = texts.flatMap(::monthsBilled).toSet().singleOrNull()

private fun monthsBilled(text: String): Set<Int> =
    BILLED
        .flatMap { it.findAll(text) }
        .map { it.groupValues[1] }
        .filter { it.length > SHORT_FOR || it == "mai" || it == "may" }
        .mapNotNull { MONTH_NUMBERS[it] }
        .toSet()

/** A month of three letters is mostly another word: "mar" is the sea in Italian. */
private const val SHORT_FOR = 3

private const val NOUN =
    """(?:payment|invoice|bill|premium|instalment|rent|\p{L}{0,20}rechnung|\p{L}{0,20}zahlung(?:seingang)?|""" +
        """\p{L}{0,20}prämie|\p{L}{0,12}beitrag|miete|facture|paiement|règlement|prime|cotisation|loyer|""" +
        """fattura|pagamento|bolletta|premio|rata|affitto|canone)"""

private const val BILL = """(?:invoice|bill|\p{L}{0,20}rechnung|facture|fattura|bolletta)"""

private val BILLED =
    listOf(
        // "Bill for April", "facture d'avril", and not "a payment of April 12".
        """(?<![\p{L}])$NOUN (?:(?:for|of|für|vom|von|de|du|pour|di|del|per) |d')(\p{L}{3,12})(?![\p{L}])""" +
            """(?! ?\d{1,2}(?!\d))""",
        """(?<![\p{L}])$NOUN (\p{L}{3,12}) (?=(?:19|20)\d\d)""",
        // "Your April invoice", and not "12 April payment" or "we may invoice you".
        """(?<![\p{L}\d])(?<!\d[ .])(?<!(?:we|you|i|they) )(\p{L}{3,12})[ -]$NOUN(?![\p{L}])""",
        """(?<![\p{L}])(?:(?:month of|für den monat|mois de|mese di) |mois d')(\p{L}{3,12})(?![\p{L}])""",
        // "Invoice of £38 for May", "the bill for your lessons in May".
        """(?<![\p{L}])$BILL (?:of|for|über|von|de|pour|di|per) (?:[^.!?,;]|(?<=\d)[.,](?=\d)){1,30}? """ +
            """(?:for|in|für|pour|per|di) (\p{L}{3,12})(?![\p{L}])(?! ?\d{1,2}(?!\d))""",
    ).map(::foldedRegex)

/** The next bill, and one the reader gets with this mail, are not what was paid. */
private val NEXT_BILL =
    foldedRegex(
        """(?<![\p{L}])(?:next|upcoming|following|nächste[rsmn]?|kommende[rsmn]?|prochaine?|suivante?|""" +
            """prossim[oa]|successiv[oa])(?![\p{L}])""",
    )

private val ATTACHED = foldedRegex("""(?<![\p{L}])(?:attached|anbei|anhang|ci-joint|allegat[oa])(?![\p{L}])""")

private val A_RECEIPT =
    foldedRegex(
        """(?<![\p{L}])(?:receipt|\p{L}{0,12}quittung|(?:votre|le|un) reçu|quittance|ricevuta|quietanza)(?![\p{L}])""",
    )

private val ALREADY = foldedRegex("""(?<![\p{L}])(?:already|bereits|déjà|già)(?![\p{L}])""")
private val A_PAYMENT =
    foldedRegex(
        """(?<![\p{L}])(?:payment|\p{L}{0,12}zahlung(?:seingang)?|paiement|règlement|pagamento|""" +
            """versamento)(?![\p{L}])""",
    )

private val ARRIVED =
    foldedRegex(
        """(?<![\p{L}])(?:received|thank(?:s| you)|erhalten|eingegangen|danke\p{L}{0,2}|gutgeschrieben|""" +
            """reçue?|merci|ricevut[oa]|grazie)(?![\p{L}])""",
    )

private val PAYING =
    foldedRegex(
        """(?<![\p{L}])(?:paid|payment|received|settles?|credited|applied|\p{L}{0,12}zahlung(?:seingang)?|""" +
            """bezahlt|überwiesen|überweisung|gutgeschrieben|beglichen|paiement|règlement|réglée?|payée?|""" +
            """pagamento|pagat[oa]|versamento|saldat[oa])(?![\p{L}])""",
    )

/** "La facture de décembre est réglée" under the subject "Facture de janvier": the month is another. */
internal fun namesAnotherMonth(
    sentence: String,
    title: String,
): Boolean = MONTHS_BILL.find(sentence)?.let { NAMED_MONTH.find(it.value) }?.let { it.value !in title } == true

private val NAMED_MONTH = foldedRegex("""(?<![\p{L}])$MONTH(?![\p{L}])""")
