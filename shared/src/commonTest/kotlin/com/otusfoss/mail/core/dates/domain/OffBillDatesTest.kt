package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val PLEASE = "Please pay by 29 January."

/** A bill that was taken back or settled has no deadline left. */
class OffBillDatesTest {
    private fun off(vararg texts: String) = check(*texts.map { DateCase(it, "$it\n$PLEASE") }.toTypedArray())

    private fun stands(vararg texts: String) = check(*texts.map { DateCase(it, "$it\n$PLEASE", DUE) }.toTypedArray())

    @Test
    fun aCancelledBillIsOff() =
        off(
            "Invoice INV-0042 has been cancelled.",
            "We've cancelled invoice INV-0042.",
            "Acme has voided invoice INV-0042.",
            "Your bill is void.",
            "Die Rechnung RE-2027-0118 wurde storniert.",
            "Wir haben die Rechnung RE-2027-0118 storniert.",
            "Votre facture n° 12 a été annulée.",
            "La fattura 12 è stata annullata.",
        )

    @Test
    fun aBillThatNeedsNoPaymentIsOff() =
        off(
            "The invoice no longer needs to be paid.",
            "You don't need to pay it.",
            "Die Rechnung muss nicht mehr bezahlt werden.",
            "Cette facture n'est plus à payer.",
            "La fattura non va più pagata.",
            "Für diese Rechnung müssen Sie nichts mehr bezahlen.",
        )

    @Test
    fun aCreditNoteTakesTheBillBack() {
        off("Credit note CN-12", "Gutschrift Nr. 7", "Nota di credito 4")
        check(
            DateCase("credit note", PLEASE, subject = "Credit note CN-12"),
            DateCase("Stornorechnung", PLEASE, subject = "Stornorechnung RE-2027-0118"),
            DateCase("avoir", PLEASE, subject = "Votre avoir n° 12"),
            DateCase("annulation", PLEASE, subject = "Annulation de votre facture"),
            DateCase("to have", PLEASE, DUE, "Vous allez avoir une réponse"),
        )
    }

    @Test
    fun otherCancellationsKeepTheBill() =
        stands(
            "If the invoice has been cancelled, ignore this.",
            "The payment for your invoice was cancelled.",
            "Cancelled invoices are shown in red.",
            "You don't need to pay until 29 January.",
            "Credit note for CHF 5.00 applied to your account last year",
        )

    @Test
    fun aSettledBillIsPaid() =
        off(
            "We've received your payment of £84.17 for this bill.",
            "Ihre Rechnung wurde beglichen.",
            "Your invoice has been settled.",
            "Votre facture est soldée.",
            "Stato pagamento: pagato",
            "Payment status: paid",
            "Total: \$48.00\nAmount paid: \$48.00",
            "Gesamtbetrag: 48,00 €\nBezahlt: 48,00 €",
        )

    @Test
    fun newsOfSomePaymentGivesWayToARequest() {
        check(DateCase("alone", "Ihre Zahlung ist eingegangen.\nDue date: 29 January 2027"))
        stands("Ihre Zahlung ist eingegangen.")
    }

    @Test
    fun aStockLineAboutAnEarlierPaymentKeepsTheBill() =
        stands(
            "Ihre letzte Zahlung ist eingegangen.",
            "We've received your payment of £80.00 for this bill on 28 December 2026.",
            "Ihre Zahlung ist bei uns eingegangen. Vielen Dank.\nOffener Betrag: 84,17 €",
            "Abbiamo ricevuto il pagamento di dicembre.",
            "Total: \$48.00\nAmount paid: \$20.00",
            "Total: \$48.00\nAmount paid: \$48.00\nAmount due: \$12.00",
        )

    @Test
    fun aBillThatReplacesACancelledOneStaysDue() =
        stands(
            "We have cancelled invoice INV-0042. This one replaces it.",
            "Invoice INV-0042 has been cancelled.\nInvoice INV-0043: CHF 80.00",
            "Gutschrift\nTreuebonus: CHF -10.00\nRechnungsbetrag: CHF 79.00",
        )

    @Test
    fun aPartialCreditLeavesTheBalanceDue() =
        check(
            DateCase(
                "left to pay",
                "We have credited £40.00. £300.00 is left to pay.\n$PLEASE",
                DUE,
                "Credit note for invoice 2041",
            ),
            DateCase(
                "discount",
                "Bitte überweisen Sie CHF 100.00 bis 29. Januar 2027.",
                DUE,
                "Rechnung Januar mit Gutschrift",
            ),
        )

    @Test
    fun noReplacementIsNoNewBill() = off("We have cancelled invoice INV-0042. No replacement is needed.")

    @Test
    fun nothingDueTodayOrForOneThingKeepsTheBill() =
        stands(
            "No payment is due today.",
            "No payment is required at this time.",
            "Heute ist keine Zahlung erforderlich.",
            "No payment is required for shipping.",
            "You don't need to pay for delivery.",
            "You don't need to pay at this time.",
        )

    @Test
    fun aBillThatNeedsNoPaymentAtAllIsOff() = off("No payment is required.", "No payment is needed, thank you.")
}
