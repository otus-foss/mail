package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a later mail says about the money or the bill, in everyday words. */
class MoneyArrivedTest {
    @Test
    fun moneyThatCameInTakesTheBillBack() =
        billTakenBack(
            "Your transfer landed this morning, thank you.",
            "We can see your payment on our side.",
            "Ihr Geld ist heute eingetroffen.",
            "Nous avons bien reçu votre virement.",
            "Il Suo bonifico è arrivato, grazie.",
        )

    @Test
    fun aBillThatWasAMistakeOrIsSettledIsGone() =
        billTakenBack(
            "Please ignore this invoice, it was sent by mistake.",
            "Your insurer has settled the bill in full.",
            "Ihr Konto ist ausgeglichen. Besten Dank.",
            "Votre mutuelle a réglé la totalité.",
            "Per questa fattura Lei non deve fare nulla.",
            "Die 640 Franken sind eingegangen, damit ist die Sache für uns erledigt.",
            "I 640 franchi sono arrivati, per noi la questione è chiusa.",
        )

    @Test
    fun moneyNotInMoneyBackAndAnotherBillLeaveIt() =
        billStays(
            "We can't see your payment yet.",
            "Wir können Ihre Zahlung nicht zuordnen.",
            "You will receive the money within five days.",
            "Thanks for your payment for the December bill.",
            "Your insurance has covered 80% of the bill.",
            "Have you already paid? Then please ignore this invoice.",
            "Non risulta ancora il Suo bonifico.",
            "Nothing to pay for delivery, the rest is as invoiced.",
            "There's nothing to pay for the callout itself, only what is on the invoice.",
            "Les 200 francs sont arrivés, il reste 440 francs à régler.",
        )

    private fun takesTheBillBack(text: String): Boolean =
        withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Due }

    private fun billTakenBack(vararg texts: String) = texts.forEach { assertTrue(takesTheBillBack(it), it) }

    private fun billStays(vararg texts: String) = texts.forEach { assertFalse(takesTheBillBack(it), it) }
}
