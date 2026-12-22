package com.otusfoss.mail.core.dates.domain

/**
 * Whether the mail says its bill is paid. A mail that asks for money keeps its bill, unless a
 * sentence states that this bill is paid. News of a payment counts only in a mail that asks for
 * nothing, since there it can be of no other bill. The folded subject [title] follows the same rules
 * and gives way to a body that asks. [body] is the money of the lines below the subject.
 */
internal fun saysPaid(
    title: String,
    body: Money,
    dueAhead: Boolean,
): Boolean {
    val spoken = body.sentences.filter { speaksOfABill(it.words) }
    val heading = title.takeIf(::speaksOfABill).orEmpty()

    fun someMoneyArrived(): Boolean =
        !body.asksForMoney &&
            !body.leavesARest &&
            (subjectSaysPaid(heading) || spoken.any { saysItArrived(it.words, dueAhead) })

    return spoken.any { saysThisIsPaid(it, title, body) } ||
        (!body.asksForMoney && saysThisBillInTheSubject(heading)) ||
        body.nothingLeft() ||
        body.paidItsTotal() ||
        someMoneyArrived()
}

/** A sentence about this very bill: it counts beside an amount that the mail still asks for. */
private fun saysThisIsPaid(
    sentence: Placed,
    title: String,
    body: Money,
): Boolean {
    val words = sentence.words
    return saysThisBillInTheBody(words) ||
        saysABillWasPaid(words, title, body) ||
        saysItsPaymentArrived(words, body) ||
        saysItsSumWasPaid(sentence, body) ||
        (!body.owedAfter(sentence.end) && saysItsStateIsPaid(words))
}

private fun saysThisBillInTheBody(sentence: String): Boolean =
    says(sentence, THIS_BILL_PAID) && !EARLIER_BILL.containsMatchIn(sentence)

private fun saysThisBillInTheSubject(title: String): Boolean = title.isNotEmpty() && saysThisBillInTheBody(title)

/**
 * "Invoice INV-0042 was paid" or "we received your payment for invoice INV-0042", which may also be
 * told of another bill: an earlier one, or one with another number. Beside money that is asked for,
 * the number has to be this mail's: in its subject, or a second time on the page.
 */
private fun saysABillWasPaid(
    sentence: String,
    title: String,
    body: Money,
): Boolean {
    val told =
        says(sentence, A_BILL_PAID) ||
            (!body.leavesARest && !namesAnotherTime(sentence) && says(sentence, THIS_PAYMENT_ARRIVED))
    return told &&
        !namesAnEarlierBill(sentence) &&
        isAboutThisBill(sentence, body.page) &&
        (!body.asksForMoney || billNumbers(sentence).any { it in billNumbers(title) || body.numbersTwice(it) })
}

/** "Your payment of £84.17 went through", under a bill for £84.17. */
private fun saysItsSumWasPaid(
    sentence: Placed,
    body: Money,
): Boolean =
    !body.asksToPay &&
        !body.leavesARest &&
        !body.owedAfter(sentence.end) &&
        body.namesTheSumOwed(sentence) &&
        !namesAnotherTime(sentence.words) &&
        !OTHER_OR_BACK.containsMatchIn(sentence.words) &&
        says(sentence.words, PAYMENT_MADE)

/** "Your payment for this bill", with no other time and nothing left open. */
private fun saysItsPaymentArrived(
    sentence: String,
    body: Money,
): Boolean = !body.leavesARest && !namesAnotherTime(sentence) && says(sentence, PAYMENT_FOR_THIS_BILL)

/** A line that states this mail's payment: "PAID", "Payment status: Completed", "no payment needed". */
private fun saysItsStateIsPaid(sentence: String): Boolean =
    (says(sentence, STATE_OF_PAYMENT) || sentence.statesAny(NO_PAYMENT)) && !EARLIER_BILL.containsMatchIn(sentence)

/** News of some payment: this one, an amount, a sum taken from a card, or "paid in full". */
private fun saysItArrived(
    sentence: String,
    dueAhead: Boolean,
): Boolean {
    val thisTime =
        sequenceOf(THIS_PAYMENT_ARRIVED, AMOUNT_ARRIVED, DONE_PAYMENT)
            .any { says(sentence, it) } &&
            !namesAnotherTime(sentence) &&
            !OTHER_OR_BACK.containsMatchIn(sentence)
    return thisTime ||
        (says(sentence, PAID_IN_FULL) && !namesAnEarlierBill(sentence)) ||
        (!dueAhead && says(sentence, PAID_WORDS))
}

/**
 * Whether [text], folded, holds a part of any word that pays or takes back a bill, which most
 * sentences do not, so the longer patterns are left alone.
 */
internal fun speaksOfABill(text: String): Boolean = BILL_STEMS.any { it in text }

private val BILL_STEMS =
    listOf("pay", "paid", "paie", "paga", "zahl", "regl", "receipt", "quittung", "dankend", "balance", "due") +
        listOf("betrag", "saldo", "saldat", "solde", "beglich", "settle", "acquitt", "cancel", "void") +
        listOf("withdrawn", "storn", "aufgehoben", "annul", "credit", "gutschrift", "avoir", "money") +
        listOf(
            "charge",
            "debit",
            "belast",
            "abgebucht",
            "eingezogen",
            "addebit",
            "buon fine",
            "took",
            "taken",
            "prelev",
        )

/**
 * "Invoice 5512 - PAID", "Payment received". A subject that reminds, wants something or says what
 * has not happened says no such thing.
 */
private fun subjectSaysPaid(title: String): Boolean =
    !ASKS_STILL.containsMatchIn(title) &&
        sequenceOf(PAID_ALONE, RECEIPT, PAYMENT_ARRIVED, DONE_PAYMENT, THANKS_FOR_PAYMENT)
            .any { says(title, it) && !(it != THANKS_FOR_PAYMENT && namesAnEarlierPayment(title)) }

/** Stated, and not turned round: "has not been paid", "non réglée". */
private fun says(
    sentence: String,
    paid: Regex,
): Boolean = paid.findAll(sentence).any { !sentence.negates(it.range) && sentence.states(it.range) }

/** "Last month", "on 28 December", "your January payment": not the payment this bill asks for. */
private fun namesAnotherTime(sentence: String): Boolean =
    EARLIER.containsMatchIn(sentence) || writtenDates(sentence, sentence).isNotEmpty()

private fun namesAnEarlierPayment(title: String): Boolean = EARLIER_BILL.containsMatchIn(title)

private fun namesAnEarlierBill(sentence: String): Boolean =
    EARLIER_BILL.containsMatchIn(sentence) || MONTHS_BILL.containsMatchIn(sentence)
