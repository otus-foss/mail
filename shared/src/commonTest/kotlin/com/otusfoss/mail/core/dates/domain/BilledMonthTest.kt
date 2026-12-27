package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Thanks for one month's payment leave another month's bill, whenever that one is due. */
class BilledMonthTest {
    @Test
    fun thanksForAnotherMonthLeaveTheBill() =
        listOf(
            "Your premium for May" to "Ihre Zahlung für den Monat April" to "Vielen Dank für Ihre Zahlung.",
            "Your invoice for May" to "Your April payment" to "Thank you, we have received your payment.",
            "Votre facture de mai" to "Votre paiement d'avril" to "Nous avons bien reçu votre paiement.",
            "Fattura di maggio" to "Pagamento ricevuto" to "Il suo pagamento è per il mese di aprile.",
            "Ihre Rechnung Mai 2027" to "Zahlung erhalten" to "Ihre Zahlung deckt die Rechnung vom April.",
            "Your invoice for May" to "Re: Your invoice for May" to "Thank you for your April payment.",
            "Ihre Rechnung Mai 2027" to "AW: Ihre Rechnung Mai 2027" to
                "Danke für Ihre Zahlung für den Monat April.",
            "Your invoice of £38 for May" to "Payment received" to "Thank you for your April payment.",
            "Votre facture de 38 € pour mai" to "Paiement reçu" to
                "Merci pour votre paiement du mois d'avril.",
        ).forEach { (subjects, thanks) -> assertEquals(false, takes(subjects.first, subjects.second, thanks), thanks) }

    @Test
    fun thanksForThisMonthOrForNoneTakeTheBill() =
        listOf(
            "Your invoice for May" to "Your May payment" to "Thank you, we have received your payment.",
            "Your invoice for May" to "Payment received in April" to "Thank you, we have received your payment.",
            "Your invoice for May" to "Payment received" to "Your payment of 12 April has arrived.",
            "Your invoice for May" to "Re: Your invoice for May" to "Thank you, we have received your payment.",
            "Your invoice" to "Your April payment" to "Thank you, we have received your payment.",
            "Your invoice for May" to "Payment received" to
                "Thank you for your payment. Your next bill for June follows.",
            "Your invoice for May" to "Your receipt" to
                "We have your payment. Your premium for June is attached.",
            "Invoice for May 2027" to "Payment received" to
                "Thank you for your payment of 80.00 on 3 April. Your June invoice will be sent on 1 June.",
            "Rechnung Mai 2027" to "Zahlungseingang" to
                "Wir haben Ihre Zahlung erhalten. Die Rechnung für Juni erhalten Sie in drei Wochen.",
        ).forEach { (subjects, thanks) -> assertEquals(true, takes(subjects.first, subjects.second, thanks), thanks) }

    @Test
    fun anAttachedReceiptOrADecimalPointKeepsTheMonths() =
        listOf(
            "Your May invoice" to "Payment received" to
                "Thank you for your April payment, your receipt is attached.",
            "Your invoice of £38.50 for May" to "Payment received" to "Thank you for your April payment.",
        ).forEach { (subjects, thanks) -> assertEquals(false, takes(subjects.first, subjects.second, thanks), thanks) }

    /** Whether the later mail takes back the date of the bill whose mail is headed [bill]. */
    @Test
    fun aPaymentForAnEarlierMonthLeavesTheBillOfMay() {
        val owed = MailDate(DateKind.Due, LocalDate(2027, 5, 29), source = DateSource.Words("", 0, 0), billed = 5)
        val thanks = listOf("We have already received your April payment.")
        assertEquals(emptyList(), withdrawals("Re: Your invoice for May", thanks, MAY).filter { it.covers(owed) })
    }

    private fun takes(
        bill: String,
        later: String,
        thanks: String,
    ): Boolean {
        val owed = DateMail(bill, listOf("Amount: £61.40\nPlease pay by: 30 April 2027"), ARRIVED_ON)
        val date = findWrittenDates(owed).single()
        return withdrawals(later, listOf(thanks), ARRIVED_ON).any { it.covers(date) }
    }

    private companion object {
        val ARRIVED_ON = LocalDate(2027, 4, 1)
        val MAY = LocalDate(2027, 5, 2)
    }
}
