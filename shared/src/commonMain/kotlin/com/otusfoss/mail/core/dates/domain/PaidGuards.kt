package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/**
 * Whether the mail says its bill is paid. A mail that asks for money keeps its bill, unless a
 * sentence states that this bill is paid. News of a payment counts only in a mail that asks for
 * nothing, since there it can be of no other bill. The folded subject [title] follows the same rules
 * and gives way to a body that asks. [body] is the money of the lines below the subject, and [news]
 * is what of the subject this mail states, which in a reply is nothing.
 */
internal fun saysPaid(
    title: String,
    body: Money,
    dueAhead: Boolean,
    news: String = title,
): Boolean {
    val spoken =
        body.sentences.filter {
            speaksOfABill(it.words) &&
                !MESSAGE_ABOUT_PAYING.containsMatchIn(it.words) &&
                !numbersAnotherBill(it.words, title)
        }
    val heading = news.takeIf(::speaksOfABill).orEmpty()

    return spoken.any { saysThisIsPaid(it, title, body) } ||
        (!body.asksForMoney && saysThisBillInTheBody(heading)) ||
        body.nothingLeft() ||
        body.paidItsTotal() ||
        saysSomeMoneyArrived(heading, body, spoken, dueAhead)
}

/** A sentence about this very bill: it counts beside an amount that the mail still asks for. */
private fun saysThisIsPaid(
    sentence: Placed,
    title: String,
    body: Money,
): Boolean {
    val words = sentence.words
    return (saysThisBillInTheBody(words) && !(body.asksForMoney && namesAnotherMonth(words, title))) ||
        (
            !paysOnlyAPart(sentence, body) &&
                (
                    saysABillWasPaid(words, title, body) ||
                        (isAboutThisBill(words, title, body) && saysItsPaymentArrivedOrIsSet(words, body))
                )
        ) ||
        (isAboutThisBill(words, title, body) && saysItsSumWasPaid(sentence, body)) ||
        (!body.owedAfter(sentence.end) && saysItsStateIsPaid(words))
}

private fun saysThisBillInTheBody(sentence: String): Boolean =
    !EARLIER_BILL.containsMatchIn(sentence) &&
        (says(sentence, THIS_BILL_PAID) || (says(sentence, NOTHING_LEFT_TO_PAY) && !saysOnlyOneThingIsFree(sentence)))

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
        isAboutThisBill(sentence, title, body) &&
        (!body.asksForMoney || billNumbers(sentence).any { it in billNumbers(title) || (body.numbered[it] ?: 0) > 1 })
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

/**
 * "Your payment for this bill", with no other time and nothing left open. A payment that is
 * scheduled from the reader's account counts too, since there is nothing left for them to do.
 */
private fun saysItsPaymentArrivedOrIsSet(
    sentence: String,
    body: Money,
): Boolean =
    !body.leavesARest &&
        (
            (!namesAnotherTime(sentence) && says(sentence, PAYMENT_FOR_THIS_BILL)) ||
                (!body.asksToPay && says(sentence, PAYMENT_SCHEDULED))
        )

/** A line that states this mail's payment: "PAID", "Payment status: Completed", "no payment needed". */
private fun saysItsStateIsPaid(sentence: String): Boolean =
    (says(sentence, STATE_OF_PAYMENT) || sentence.statesNothingToPay(NO_PAYMENT)) &&
        !EARLIER_BILL.containsMatchIn(sentence)

/** Stated, and not turned round or only supposed: "has not been paid", "may have been paid". */
internal fun says(
    sentence: String,
    paid: Regex,
): Boolean =
    paid.findAll(sentence).any {
        !sentence.negates(it.range) &&
            !PERHAPS.containsMatchIn(sentence.take(it.range.last + 1)) &&
            sentence.states(it.range)
    }

private val PERHAPS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:may|might|could)(?: \p{L}{1,10})? have|perhaps|maybe|possibly|vielleicht|""" +
            """eventuell|womöglich|peut-être|forse|magari)(?![\p{L}])""",
    )

/** "Last month", "on 28 December", "your January payment": not the payment this bill asks for. */
internal fun namesAnotherTime(sentence: String): Boolean =
    EARLIER.containsMatchIn(sentence) || writtenDates(sentence, sentence).isNotEmpty()

internal fun namesAnEarlierBill(sentence: String): Boolean =
    EARLIER_BILL.containsMatchIn(sentence) || MONTHS_BILL.containsMatchIn(sentence)
