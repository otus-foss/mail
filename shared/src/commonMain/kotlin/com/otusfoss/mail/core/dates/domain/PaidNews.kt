package com.otusfoss.mail.core.dates.domain

/**
 * Whether the subject [heading] or one of the [spoken] sentences tells that some payment arrived.
 * Only a mail that asks for nothing is asked this.
 */
internal fun saysSomeMoneyArrived(
    heading: String,
    body: Money,
    spoken: List<Placed>,
    dueAhead: Boolean,
): Boolean =
    !body.asksForMoney &&
        !body.leavesARest &&
        (subjectSaysPaid(heading) || spoken.any { saysItArrived(it.words, dueAhead) })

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
        (!dueAhead && says(sentence, PAID_WORDS) && !OTHER_OR_BACK.containsMatchIn(sentence))
}

/**
 * "Invoice 5512 - PAID", "Payment received". A subject that reminds, wants something or says what
 * has not happened says no such thing.
 */
private fun subjectSaysPaid(title: String): Boolean =
    !ASKS_STILL.containsMatchIn(title) &&
        sequenceOf(PAID_ALONE, RECEIPT, PAYMENT_ARRIVED, DONE_PAYMENT, THANKS_FOR_PAYMENT)
            .any { says(title, it) && !namesAnEarlierBill(title) }

/**
 * "Your payment of £20 for this invoice" beside "Balance due: £80" pays a part of it: the sum it
 * names is none that is asked for, or it names none and more is asked for below.
 */
internal fun paysOnlyAPart(
    sentence: Placed,
    body: Money,
): Boolean =
    if (SUM_NAMED.containsMatchIn(sentence.words)) {
        body.asksForASum && !body.namesTheSumOwed(Placed(sentence.words, Int.MAX_VALUE))
    } else {
        body.owedAfter(sentence.end)
    }
