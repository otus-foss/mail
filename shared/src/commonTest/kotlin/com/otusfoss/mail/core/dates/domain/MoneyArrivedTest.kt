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
    fun aNamedSumThatCameInTakesTheBillBack() =
        billTakenBack(
            "Your payment of £145.00 was received on 30.01.2027.",
            "Ihre Überweisung über 184,30 EUR ist am 30.01.2027 bei uns eingegangen.",
            "Votre virement de 184,30 € est bien arrivé le 30.01.2027.",
            "Die 184,30 sind heute angekommen, danke Ihnen.",
            "I 312,00 sono arrivati ieri, grazie.",
        )

    @Test
    fun moneyThatTheSenderSawTakesTheBillBack() =
        billTakenBack(
            "I've seen your transfer, thank you.",
            "Ihre Zahlung habe ich gestern auf dem Konto gesehen, vielen Dank.",
            "J'ai vu votre virement ce matin, merci.",
            "Ho visto stamattina il suo bonifico di 312 euro, la ringrazio.",
        )

    @Test
    fun anAccountInOrderTakesTheBillBack() =
        billTakenBack(
            "Account 700 118 442 is now settled.",
            "Your £145 landed this morning, so you're all square for the season.",
            "Das Vertragskonto 700 118 442 ist damit ausgeglichen.",
            "Votre compte n° 700 118 est désormais à jour.",
            "Con questo lei è in regola fino all'autunno.",
        )

    @Test
    fun aReaderWhoIsUpToDateOwesNothing() =
        billTakenBack(
            "You're all up to date.",
            "You are up to date with your payments.",
            "Vous êtes à jour.",
            "Tu es donc à jour.",
            "Lei è in regola.",
            "Sei quindi in regola con i pagamenti.",
        )

    @Test
    fun aReaderWhoIsUpToDateWithSomethingElseStillOwes() =
        billStays(
            "The minutes are attached, so now you are up to date.",
            "You're all up to date with your vaccinations.",
            "Please check that you are up to date with your payments.",
            "Vous êtes à jour dans vos vaccins.",
            "Comme ça, tu es à jour sur le projet.",
            "Sei in regola con i documenti per la gita.",
        )

    @Test
    fun aPaymentThatIsWrongOrStillAwaitedLeavesTheBill() =
        billStays(
            "I've seen your payment, but it is 20 short.",
            "Ho visto il suo bonifico, ma l'importo è sbagliato.",
            "Auf dem Konto ist von den 143,20 Euro noch nichts angekommen.",
            "Je n'ai encore rien reçu de votre virement.",
        )

    @Test
    fun aPaymentThatIsOnlySupposedLeavesTheBill() =
        billStays(
            "Your invoice may have been paid already.",
            "Your bill may already have been paid.",
            "Your invoice might have been paid already.",
            "Perhaps your invoice has been paid already.",
            "Vielleicht wurde Ihre Rechnung schon bezahlt.",
            "Votre facture a peut-être déjà été payée.",
            "Forse la sua fattura è già stata pagata.",
        )

    @Test
    fun aSumOrAnAccountThatIsNotInOrderLeavesTheBill() =
        billStays(
            "The 14.30 has arrived late, sorry if I sounded short on the phone.",
            "I've seen that your payment is still missing.",
            "Ihre Überweisung über 184,30 EUR ist bis heute nicht eingegangen.",
            "Das Konto 700 118 442 ist noch nicht ausgeglichen.",
            "Sobald die 184,30 angekommen sind, melde ich mich.",
            "Merci de vérifier que vos coordonnées sont à jour.",
            "Ho visto che il suo bonifico non è ancora arrivato.",
            "Per essere in regola basta pagare entro il termine.",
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

    @Test
    fun aPaymentThatFallsShortLeavesTheBill() =
        billStays(
            "We received your payment, but it is £20 short.",
            "I've seen your payment, but it is £20.00 short.",
            "Your transfer landed. You still owe £40.",
        )

    @Test
    fun aMessageAboutThePaymentIsNotThePayment() {
        billStays(
            "We have received your email about your payment and are looking into it.",
            "Thank you, we have received your request to split the payment.",
            "Danke für Ihre Frage zur Zahlung.",
            "Wir haben Ihre Anfrage zur Zahlung erhalten.",
            "Nous avons bien reçu votre question sur le paiement.",
        )
        billTakenBack("We received your message and your payment has arrived.")
    }

    @Test
    fun aPaymentThatMustStillArriveLeavesTheBill() =
        billStays(
            "As agreed, payment must be received within 14 days.",
            "Your payment must be received in full.",
            "Your payment might have arrived.",
            "Ihre Zahlung muss innert 10 Tagen bei uns eingegangen sein.",
            "Votre paiement doit être reçu sous 10 jours.",
        )

    @Test
    fun askingWhetherTheAccountIsClearLeavesTheBill() = billStays("Your account is clear?", "Il suo conto è in regola?")

    @Test
    fun thanksInAdvanceForSomethingElseKeepsTheReceipt() =
        billTakenBack(
            "We have received your payment of £340.00. Please send us your new address. Thank you in advance.",
        )

    @Test
    fun aGermanSumThatHasNotComeLeavesTheBill() {
        billStays(
            "Ihre Zahlung über CHF 84.17 ist noch nicht eingegangen.",
            "Ihre Zahlung von 84,17 € ist noch nicht bei uns eingegangen.",
            "Ihre Zahlung von CHF 84.17 steht noch aus.",
        )
        billTakenBack("Ihre Zahlung über CHF 84.17 ist bei uns eingegangen.")
    }

    @Test
    fun aHopeOrAConditionThatClosesTheSentenceIsNoPayment() {
        billStays("I hope your invoice has been paid.", "Your invoice is paid, if the transfer goes through.")
        billTakenBack("Your invoice has been paid.")
    }

    @Test
    fun aDocumentWithAPriceThatArrivedLeavesTheBill() =
        billStays("We've received your £200 invoice.", "We received the £200 quote for the work.")

    private fun takesTheBillBack(text: String): Boolean =
        withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Due }

    private fun billTakenBack(vararg texts: String) = texts.forEach { assertTrue(takesTheBillBack(it), it) }

    private fun billStays(vararg texts: String) = texts.forEach { assertFalse(takesTheBillBack(it), it) }
}
