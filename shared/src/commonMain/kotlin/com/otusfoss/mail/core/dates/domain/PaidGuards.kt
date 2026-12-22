package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the mail says its bill is paid. Reminders and stock sentences speak of payments too, so in
 * a body only a sentence about this bill counts while a due date lies [dueAhead]. News of a payment
 * that names another time, or stands in a mail whose [page] still states an open amount, is about
 * an earlier one. The folded subject [title] counts when it says that a payment arrived.
 */
internal fun saysPaid(
    title: String,
    sentences: List<String>,
    page: String,
    dueAhead: Boolean,
): Boolean {
    val open = lazy { statesAnOpenAmount(page) }
    val spoken = sentences.filter(::speaksOfABill)

    fun settled() =
        saysItArrived(spoken, page) || paidItsTotal(page) || owesNothing(page) || spoken.any(::saysPaidInFull)

    return subjectSaysPaid(title, open, dueAhead) ||
        spoken.any { says(it, THIS_BILL_PAID) || (!dueAhead && says(it, PAID_WORDS)) } ||
        spoken.any { saysABillWasPaid(it, title, page, open) } ||
        (!open.value && !leavesARest(page) && settled())
}

/** This payment, or the amount the mail speaks of, is said to have arrived. */
private fun saysItArrived(
    spoken: List<String>,
    page: String,
): Boolean =
    spoken.any { says(it, THIS_PAYMENT_ARRIVED) && !namesAnotherTime(it) } ||
        spoken.any { saysTheAmountArrived(it, page) }

/**
 * "Invoice INV-0042 was paid", which may also be told of another bill: an earlier one, one with
 * another number, or one beside an amount that is still open.
 */
private fun saysABillWasPaid(
    sentence: String,
    title: String,
    page: String,
    open: Lazy<Boolean>,
): Boolean =
    says(sentence, A_BILL_PAID) &&
        !sentence.endsWith('?') &&
        !namesAnEarlierBill(sentence) &&
        isAboutThisBill(sentence, page) &&
        (!open.value || billNumbers(sentence).any { it in billNumbers(title) })

/** "We've received your payment of £49", with no request for money beside it. */
private fun saysTheAmountArrived(
    sentence: String,
    page: String,
): Boolean = says(sentence, AMOUNT_ARRIVED) && !namesAnotherTime(sentence) && !ASKS_FOR_MONEY.containsMatchIn(page)

private fun saysPaidInFull(sentence: String): Boolean =
    says(sentence, PAID_IN_FULL) && !namesAnEarlierBill(sentence) && !A_PART.containsMatchIn(sentence)

/**
 * Whether [text], folded, holds a part of any word that pays or takes back a bill, which most
 * sentences do not, so the longer patterns are left alone.
 */
internal fun speaksOfABill(text: String): Boolean = BILL_STEMS.any { it in text }

private val BILL_STEMS =
    listOf("pay", "paid", "paie", "paga", "zahl", "regl", "receipt", "quittung", "dankend", "balance", "due") +
        listOf("betrag", "saldo", "saldat", "solde", "beglich", "settle", "acquitt", "cancel", "void") +
        listOf("withdrawn", "storn", "aufgehoben", "annul", "credit", "gutschrift", "avoir", "money")

/**
 * "Invoice 5512 - PAID", "Payment received", and no reminder that thanks in advance. A subject that
 * only thanks gives way to a bill the mail still states as open.
 */
private fun subjectSaysPaid(
    title: String,
    open: Lazy<Boolean>,
    dueAhead: Boolean,
): Boolean =
    says(title, THIS_BILL_PAID) ||
        (
            !ASKS_STILL.containsMatchIn(title) &&
                !NEGATION.containsMatchIn(title) &&
                (
                    PAID_ALONE.containsMatchIn(title) ||
                        RECEIPT.containsMatchIn(title) ||
                        (PAYMENT_ARRIVED.containsMatchIn(title) && !(namesAnotherTime(title) && open.value)) ||
                        (THANKS_FOR_PAYMENT.containsMatchIn(title) && !(dueAhead && open.value))
                )
        )

/** A reminder's "if you have already paid" says nothing, and neither does "has not been paid". */
private fun says(
    sentence: String,
    paid: Regex,
): Boolean =
    !isHypothetical(sentence) &&
        paid.findAll(sentence).any { found ->
            !NEGATION.containsMatchIn(sentence.substring(maxOf(0, found.range.first - REACH), found.range.last + 1))
        }

/** "Last month", "on 28 December", "your January payment": not the payment this bill asks for. */
private fun namesAnotherTime(sentence: String): Boolean =
    EARLIER.containsMatchIn(sentence) || writtenDates(sentence, sentence).isNotEmpty()

private const val PAYMENT = """(?:\p{L}{0,12}zahlung|payment|paiement|reglement|pagamento)"""

/** The words that may stand between a payment and the word for its arrival. */
private const val SINCE =
    """(?:(?:of|to|for|von) [^ ]{1,20} )?""" +
        """(?:(?:has|have|was|is|been|now|successfully|wurde|ist|a|bien|ete|est|e|stato) ){0,3}"""

/** A word for a payment as its own noun beside the word for received. */
private val PAYMENT_ARRIVED =
    Regex(
        """(?<![\p{L}-])(?:$PAYMENT $SINCE(?:received|successful|confirmed|completed|went through|eingegangen|""" +
            """erhalten|erfolgreich|abgeschlossen|bestatigt|recu|effectue|confirme|accepte|reussi|ricevuto|""" +
            """effettuato|confermato|riuscito)|""" +
            """(?:received|got) your (?:[^ ]{1,20} )?payment|successful payment|zahlungseingang|""" +
            """dankend erhalten|abbiamo ricevuto il (?:tuo |suo )?pagamento|""" +
            """nous avons (?:bien )?recu votre (?:paiement|reglement))(?![\p{L}])""",
    )

private val THANKS_FOR_PAYMENT =
    Regex(
        """(?<![\p{L}])(?:(?:thanks|thank you) for (?:your |the )?(?:[^ ]{1,20} )?payment|""" +
            """(?:danke|vielen dank) fur (?:ihre |deine |die )?\p{L}{0,12}zahlung|""" +
            """merci pour (?:votre |ton )(?:paiement|reglement)|""" +
            """grazie per (?:il )?(?:tuo |suo )?pagamento)(?![\p{L}])""",
    )

private val BEFORE_THIS =
    listOf("last", "previous", "earlier", "letzte[mnrs]?", "vorige[mnrs]?", "vorherige[mnrs]?", "dernier") +
        listOf("dernière", "précédente?", "ultim[oa]", "scors[oa]", "precedente")

private val MONTHS =
    listOf("january", "february", "march", "april", "june", "july", "august", "september", "october", "november") +
        listOf("december", "januar", "februar", "märz", "mai", "juni", "juli", "oktober", "dezember", "janvier") +
        listOf("février", "mars", "avril", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre") +
        listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre") +
        listOf("ottobre", "dicembre")

private val EARLIER = wholeWords(BEFORE_THIS + MONTHS)

private fun namesAnEarlierBill(sentence: String): Boolean =
    EARLIER_BILL.containsMatchIn(sentence) || MONTHS_BILL.containsMatchIn(sentence)

private val EARLIER_BILL = wholeWords(BEFORE_THIS)

/** "Your December invoice", "die Rechnung vom Dezember": another bill than this one. */
private val MONTHS_BILL =
    wholeWords(MONTHS).pattern.let { month ->
        Regex("""$month $BILL_NOUN|$BILL_NOUN (?:for|of|from|vom|fur|de|d'|di|del mese di) ?$month""")
    }

/** A number or a name between a bill and what happened to it: "INV-0042", "n. 42", "2027-0042". */
private const val A_NAME = """(?: [^ ,;:!?]{1,24}){0,3}?"""

/** Words for a payment of this bill, whoever says it: the bill, the reader or the sender. */
private val A_BILL_PAID =
    Regex(
        """(?<![\p{L}])(?:""" +
            """$BILL_NOUN$A_NAME (?:has(?: already| now)? been|have been|was|is now)""" +
            """(?: \p{L}{1,12})? (?:paid|settled)|""" +
            """$BILL_NOUN$A_NAME (?:wurde|ist)(?: [^ ,;:!?]{1,20}){0,3}? (?:bezahlt|beglichen)|""" +
            """$BILL_NOUN$A_NAME (?:a(?: bien)? ete|est(?: bien)?)""" +
            """(?: \p{L}{1,14})? (?:payee|reglee|acquittee|soldee)|""" +
            """$BILL_NOUN$A_NAME (?:e(?: stata)?|e gia stata|risulta)(?: \p{L}{1,12})? (?:pagata|saldata)|""" +
            """(?:money|payment) for (?:your |the |this )?$BILL_NOUN$A_NAME""" +
            """ (?:has )?(?:arrived|(?:been|was) received)|""" +
            """you(?: have|'ve)? (?:paid|settled) (?:your |the |this |our )?$BILL_NOUN|""" +
            """(?:sie haben|du hast) (?:die|ihre|unsere|deine) $BILL_NOUN$A_NAME (?:bezahlt|beglichen)|""" +
            """(?:vous avez|tu as) (?:regle|paye) (?:la|votre|ta|notre) facture|""" +
            """(?:hai|ha|avete) (?:pagato|saldato) (?:la |la tua |la sua )?(?:fattura|bolletta)""" +
            """)(?![\p{L}])""",
    )

private val AMOUNT_ARRIVED =
    Regex(
        """(?<![\p{L}])(?:received your payment of|ihre zahlung (?:von|uber)|""" +
            """recu votre (?:paiement|reglement) de|ricevuto il (?:tuo |suo )?pagamento di)""" +
            """ (?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?)?\d""",
    )

private val ASKS_FOR_MONEY =
    wholeWords(
        listOf("please pay", "pay by", "pay before", "bitte (?:zahlen|bezahlen|überweisen|begleichen)") +
            listOf("(?:überweisen|zahlen|begleichen) sie", "veuillez (?:régler|payer)", "merci de (?:régler|payer)") +
            listOf("la preghiamo", "si prega", "pagare entro"),
    )

/** Not "to be paid in full", which asks for the money. */
private val PAID_IN_FULL =
    Regex(
        """(?<![\p{L}])(?<!be )(?<!etre )(?<!essere )(?<!until )(?:paid in full|vollstandig bezahlt|""" +
            """vollumfanglich beglichen|(?:payee|reglee) en totalite|integralement (?:payee|reglee)|""" +
            """(?:interamente|completamente) (?:pagata|saldata))(?! by| bis| werden| sein| avant| entro)(?![\p{L}])""",
    )

private val A_PART =
    wholeWords(
        listOf("deposit", "instal?lment", "anzahlung", "rate", "teilbetrag", "acompte", "acconto", "caparra"),
    )

private val PAID_ALONE =
    Regex("""(?<!to be )(?<!to get )(?<![\p{L}])(?:paid|bezahlt|payee?|pagat[ao])(?![\p{L}])""")

/** A library's "checkout receipt" lists what was borrowed, and nothing was paid. */
private val RECEIPT =
    Regex(
        """(?<![\p{L}])(?<!checkout )(?:receipt|payment confirmation|zahlungsbestatigung|quittung|""" +
            """confirmation de paiement|recu de (?:votre |ton )?(?:paiement|reglement)|conferma di pagamento|""" +
            """ricevuta di pagamento)(?![\p{L}])""",
    )

/** A subject with one of these still wants something. */
private val ASKS_STILL =
    wholeWords(
        listOf("due", "reminder", "overdue", "outstanding", "required", "needed", "failed", "declined", "get paid") +
            listOf("mahnung", "\\p{L}{0,12}erinnerung", "fällig", "offene?", "rappel", "scadenza", "sollecito"),
    )

private const val REACH = 30

private const val PAID_FR = "(?:payée|réglée|acquittée|soldée)"

private val THIS_BILL_PAID =
    Regex(
        wholeWords(
            listOf("(?:this|your) (?:invoice|bill)(?: of [^ ]{1,12})? (?:has(?: already| now)? been|is|was) paid") +
                listOf("(?:this|your) (?:invoice|bill) (?:has(?: now)? been|is|was) \\p{L}{1,12} paid") +
                listOf("(?:this|your) (?:invoice|bill) (?:has(?: now)? been|is|was)(?: \\p{L}{1,12})? settled") +
                listOf("invoice paid(?! on| after| late| by| within)", "nothing (?:for you )?to pay") +
                listOf("(?:haben sie|sie haben) bereits(?: (?:per|mit) \\p{L}{1,12})? bezahlt") +
                listOf("(?:ihre|diese) rechnung (?:wurde|ist)(?: \\p{L}{1,12}){0,2} (?:bezahlt|beglichen)") +
                listOf(
                    "(?:cette|votre) facture (?:a(?: bien)? été|est)(?: \\p{L}{1,12})? $PAID_FR",
                ) +
                listOf("facture (?:payée|acquittée|soldée)", "fattura (?:pagata|saldata)") +
                listOf("betrag dankend erhalten", "la (?:bolletta|fattura) è(?: stata)? (?:già )?(?:pagata|saldata)") +
                listOf("(?:questa|la tua|la sua|la vostra) fattura (?:è(?: stata)? )?(?:già )?(?:pagata|saldata)"),
        ).pattern +
            """|(?<![\p{L}])(?:status|stato|statut|zahlungsstatus)(?: (?:del |du )?(?:payment|pagamento|paiement))?""" +
            """ ?:? ?(?:paid|bezahlt|payee?|pagat[oa])(?![\p{L}])""",
    )

/** News of a payment for this bill, which an earlier payment can be told in too. */
private val THIS_PAYMENT_ARRIVED =
    wholeWords(
        listOf("received (?:your |the )?payment(?: of [^ ]{1,14})? for (?:this |your |the )?(?:invoice|bill)") +
            listOf(
                "zahlung (?:für|zur|zu) (?:die |der |ihre )?rechnung(?: [^ ]{1,20})? (?:ist )?(?:erhalten|eingegangen)",
            ) +
            listOf("reçu votre paiement (?:pour|de) (?:la |votre )?facture") +
            listOf("ricevuto il (?:tuo |suo )?pagamento (?:della|per la) fattura") +
            listOf("ihre zahlung ist (?:bei uns )?eingegangen", "abbiamo ricevuto il (?:tuo |suo )?pagamento") +
            listOf("votre paiement a (?:bien )?été reçu"),
    )

private val PAID_WORDS =
    wholeWords(
        listOf("has been paid", "was paid", "paid on", "paid in full", "payment received") +
            listOf("we received your payment", "we have received your payment", "thank you for your payment") +
            listOf("wurde bezahlt", "ist bezahlt", "bezahlt am", "zahlung erhalten", "zahlungseingang") +
            listOf("zahlungsbestätigung", "vielen dank für ihre zahlung", "quittung", "dankend erhalten") +
            listOf("a(?: bien)? été payée?", "paiement reçu", "confirmation de paiement", "merci pour votre paiement") +
            listOf("è stat[ao] pagat[ao]", "pagamento ricevuto", "conferma di pagamento", "ricevuta di pagamento"),
    )

private val NEGATION =
    Regex(
        // "No. 42" and "no 42" are numbers.
        """(?<![\p{L}])(?:no(?!\.| ?[a-z]{0,3}\d)|not|kein\p{L}{0,2}|nicht|pas|aucune?|non|nessun[oa]?|never)""" +
            """(?![\p{L}])|n't""",
    )
