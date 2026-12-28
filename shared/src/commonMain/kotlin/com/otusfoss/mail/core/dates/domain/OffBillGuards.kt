package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsBefore

/**
 * Whether the mail takes its bill back: a sentence or the subject [title] states that it was
 * cancelled or that nothing is to be paid, or the mail is a credit note, by its subject or a heading
 * among its [lines]. A cancelled bill that another one replaces leaves the new one, and a credit on a
 * bill that still asks for money is a line of it.
 */
internal fun saysBillOff(
    title: String,
    money: Money,
    lines: List<DateLine>,
    news: String = title,
): Boolean {
    fun cancelled() =
        money.sentences.any { takesTheBillBack(it.words) && isAboutThisBill(it.words, title, money) } ||
            (news.statesAny(BILL_OFF_TITLE) && isAboutThisBill(news, title, money))

    // A credit note leaves no amount open and states no total to be paid.
    fun credit() =
        (namesACreditNote(news, money) || lines.distinct().any { CREDIT_HEADING.matches(it.folded.trim()) }) &&
            !money.owesAnAmount &&
            !(money.statesATotal() && ASKS_TO_PAY.containsMatchIn(money.page))

    return (!money.replacesItsBill() && cancelled()) || credit()
}

/** A bill with a discount may name it in its subject, "Rechnung mit Gutschrift", and still ask to be paid. */
private fun namesACreditNote(
    news: String,
    money: Money,
): Boolean =
    CREDIT_NOTE.containsMatchIn(news) &&
        !(money.asksToPay && BILL_SUBJECT.containsMatchIn(CREDIT_NOTE.replace(news, " ")))

/** "No replacement is needed" says that there is none. */
internal fun Money.replacesItsBill(): Boolean =
    sentences.any { sentence ->
        BILL_REPLACED.findAll(sentence.words).any { !sentence.words.negates(it.range) }
    }

/** Whether what [sentence] says of a bill is said of this one: the page and the subject [title] number no other. */
internal fun isAboutThisBill(
    sentence: String,
    title: String,
    money: Money,
): Boolean {
    val named = billNumbers(sentence)
    // Not joined into one set: that would copy every number of a long list once for each sentence.
    return named.isEmpty() || (money.numbered.keys.all { it in named } && billNumbers(title).all { it in named })
}

/** "Payment for invoice 1999" under "Re: Invoice 2041" is of another bill than the subject's. */
internal fun numbersAnotherBill(
    sentence: String,
    title: String,
): Boolean {
    val ours = billNumbers(title)
    return ours.isNotEmpty() && billNumbers(sentence).let { named -> named.isNotEmpty() && named.none(ours::contains) }
}

/**
 * Whether [nothing] says that the whole bill is not to be paid at all. What is free "for delivery",
 * and what is not due "today" or "at this time", leaves the bill standing.
 */
internal fun String.statesNothingToPay(nothing: Regex): Boolean =
    nothing.findAll(this).any { said ->
        val after = said.range.last + 1
        val oneThing = FOR_ONE_THING.find(this, after)?.takeIf { FEW_WORDS.matches(substring(after, it.range.first)) }
        states(said.range) &&
            oneThing == null &&
            !NOT_DUE_NOW.matchesAt(this, after) &&
            !FOR_TODAY.containsMatchIn(wordsBefore(said.range.first, TODAY_REACH))
    }

/** The numbers that [text], folded, gives its bills. */
internal fun billNumbers(text: String): Set<String> = billNumbersIn(text).toSet()

/** Each place where [text], folded, numbers a bill. */
internal fun billNumbersIn(text: String): List<String> = BILL_NUMBER.findAll(text).map { it.groupValues[1] }.toList()

private val BILL_REPLACED =
    wholeWords(
        listOf("replaces?", "replaced", "replacement", "new invoice", "corrected invoice", "revised invoice") +
            listOf("ersetzt", "korrigierte", "neue rechnung", "remplace", "remplacée?", "rectificative") +
            listOf("nouvelle facture", "sostituisce", "sostituit[ao]", "rettificata", "nuova fattura"),
    )

private fun takesTheBillBack(sentence: String): Boolean =
    speaksOfABill(sentence) &&
        (
            (OWED_STEMS.any { it in sentence } && sentence.statesNothingToPay(NOTHING_TO_PAY)) ||
                (
                    CANCELLED_STEMS.any { it in sentence } &&
                        BILL_WAS_CANCELLED
                            .findAll(sentence)
                            .any {
                                isAboutTheBill(sentence, it) && !sentence.negates(it.range) && sentence.states(it.range)
                            }
                )
        )

/** "The payment for your invoice was cancelled" leaves the invoice as it was. */
private fun isAboutTheBill(
    sentence: String,
    found: MatchResult,
): Boolean = !FOR_THE.containsMatchIn(sentence.wordsBefore(found.range.first, LEAD))

private const val LEAD = 20

/** Parts of the words the two patterns below need, which most sentences do not hold. */
private val CANCELLED_STEMS = listOf("cancel", "void", "withdrawn", "storn", "aufgehoben", "annul")
private val OWED_STEMS = listOf("need", "nichts", "zahlt", "a payer", "a regler", "pagat")

internal const val BILL_NOUN = """(?:invoice|bill|\p{L}{0,20}rechnung|facture|fattura|bolletta)"""

private val BILL_NUMBER =
    Regex(
        """(?<![\p{L}])$BILL_NOUN(?: (?:no|nr|n[o°]|number|nummer|numero)\.?)?(?:[ \n]?[#:])?[ \n]?""" +
            """([a-z]{0,6}[-/]?\d[\w/-]{0,30})(?![\p{L}\d]|\.\d)""",
    )

private const val CANCELLED =
    """(?:cancell?ed|voided|void|withdrawn|storniert|annulliert|aufgehoben|annulee?|annullat[oa]|stornat[oa])"""

/** A number or a few words between a bill and what happened to it. */
private const val NAMED = """(?: [^ .,;:!?]{1,20}){0,4}?"""

private val BILL_WAS_CANCELLED =
    Regex(
        """(?<![\p{L}])(?:""" +
            // "Invoice INV-0042 has been cancelled", "die Rechnung wurde storniert".
            """$BILL_NOUN$NAMED (?:has been|have been|was|is|is now|wurde|ist|a ete|est|e stata|e)""" +
            """(?: [^ .,;:!?]{1,14}){0,2}? $CANCELLED|""" +
            // "We've cancelled invoice INV-0042", "has voided your invoice".
            """(?:we(?:'ve| have)?|has|have|nous avons|abbiamo)(?: \p{L}{1,14})? """ +
            """(?:cancell?ed|voided|withdrawn|annule|annullato|stornato)""" +
            """(?: (?:your|the|this|la|votre))? $BILL_NOUN|""" +
            // "Wir haben die Rechnung storniert", "die Rechnung habe ich storniert".
            """(?:habe|haben|hat)(?: [^ .,;:!?]{1,20}){0,4}? $BILL_NOUN$NAMED (?:storniert|annulliert|aufgehoben)|""" +
            """$BILL_NOUN(?: \S{0,8}\d\S{0,8})? (?:habe ich|haben wir)""" +
            """(?: \p{L}{1,14}){0,2} (?:storniert|annulliert|aufgehoben)""" +
            """)(?![\p{L}])""",
    )

private val FOR_THE = foldedRegex("""(?<![\p{L}])(?:for|of|on|against|für|zu|zur|pour|per|sur)(?: \p{L}{1,8})? $""")

private val NOTHING_TO_PAY =
    foldedRegex(
        """(?<![\p{L}])(?:no longer needs? to be paid|""" +
            """(?:you )?(?:don't|do not) need to pay(?!(?: anything)? (?:until|before|yet|now|today))|""" +
            """(?:muss|braucht) nicht (?:mehr )?(?:be)?zahlt(?: werden)?|""" +
            """(?:sie müssen|du musst|ihr müsst|""" +
            """müssen sie) (?:\p{L}{1,8} ){0,2}?nichts (?:mehr )?(?:be)?zahlen(?! (?:bis|bevor))|""" +
            """(?:muss|braucht) nicht mehr bezahlt werden|""" +
            """n'est plus a (?:payer|regler)|non va piu pagat[ao])(?![\p{L}])""",
    )

private val BILL_OFF_TITLE =
    Regex(
        """(?<![\p{L}])(?:$BILL_NOUN$NAMED $CANCELLED|(?:cancell?ed|voided) $BILL_NOUN|""" +
            """(?:annulation|annullamento|stornierung) (?:de |di |der |ihrer )?(?:votre |la |l')?$BILL_NOUN)""" +
            """(?![\p{L}])""",
    )

private const val CREDIT = """(?:credit note|gutschrift|stornorechnung|note de credit|nota di credito)"""

/** "Avoir" is also the French for "to have", so it counts only as a thing. */
private val CREDIT_NOTE =
    Regex(
        """(?<![\p{L}])(?:$CREDIT|(?:votre|un|facture d') ?avoir|avoir (?:n[o°]\.? ?|#)?[a-z]{0,5}-?\d)(?![\p{L}])""",
    )

/** A line that is nothing but the name of a credit note and its number. */
private val CREDIT_HEADING =
    Regex("""(?:ihre |your |votre )?(?:$CREDIT|avoir)(?: (?:n[or°]\.? ?|#)?[a-z]{0,5}-?\d[\w/-]{0,30})?""")

private val FEW_WORDS = Regex("""(?: [^ .,;]{1,12}){0,2} """)

private val NOT_DUE_NOW =
    foldedRegex("""(?: [^ .,;]{1,12}){0,2}? (?:now|today|at this time|jetzt|heute|aujourd'hui|oggi)(?![\p{L}])""")

private val FOR_TODAY =
    foldedRegex("""(?<![\p{L}])(?:today|at this time|heute|aujourd'hui|oggi),?(?: (?:ist|est|e|there is))? $""")

private const val TODAY_REACH = 24
