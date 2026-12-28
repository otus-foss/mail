package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val DUE = "Due 2027-01-29"
private const val PLEASE = "Please pay by 29 January."

/** A day the bill prints without asking for anything, as a receipt does. */
private const val PRINTED = "Due date: 29 January 2027"

/** A bill that says it is paid has no deadline left. */
class PaidDatesTest {
    @Test
    fun aSubjectThatConfirmsThePayment() =
        check(
            paid("Your payment has been received"),
            paid("We've received your payment"),
            paid("Thanks for your payment"),
            paid("Payment successful"),
            paid("Invoice 5512 - PAID"),
            paid("Danke für deine Zahlung"),
            paid("Zahlung eingegangen"),
            paid("Votre paiement a bien été reçu"),
            paid("Merci pour votre règlement"),
            paid("Grazie per il pagamento"),
        )

    @Test
    fun aFrenchReceiptInTheSubject() = check(paid("Reçu de paiement"), paid("Reçu de règlement"))

    @Test
    fun aSubjectThatStillWantsIt() =
        check(
            paid("Payment reminder, thank you", DUE),
            paid("Payment not received", DUE),
            paid("Invoice to be paid", DUE),
            paid("Your payment is due, thanks", DUE),
            paid("Thank you for your order", DUE),
        )

    @Test
    fun aSubjectAboutPaymentIsNoPayment() =
        check(
            paid("Your payment plan is confirmed", DUE),
            paid("Payment details confirmed", DUE),
            paid("Your payment method was confirmed", DUE),
            paid("Thanks for choosing paper-free payment", DUE),
            paid("Payment confirmation needed", DUE),
            paid("Checkout receipt from Exampleton Library", DUE),
        )

    @Test
    fun aSubjectGivesWayToABodyThatAsks() {
        val bill = "Amount due: £84.17\n$PRINTED"
        check(
            DateCase("only thanks", bill, DUE, "Thanks for your payment"),
            DateCase("received", bill, DUE, "Payment received"),
            DateCase("asked to pay", PLEASE, DUE, "Payment received"),
            DateCase("a new charge", "New charges: £84.12\n$PRINTED", DUE, "Zahlung eingegangen"),
        )
    }

    @Test
    fun tableCells() =
        check(
            DateCase("Status", "Status PAID\n$PLEASE"),
            DateCase("Bezahlt", "Status Bezahlt\nZahlbar bis 29.01.2027"),
            DateCase("Statut", "Statut Payée\nÀ payer avant le 29/01/2027"),
        )

    @Test
    fun zeroBesideWhatIsOwed() =
        check(
            DateCase("balance", "Balance: \$0.00\n$PLEASE"),
            DateCase("new balance", "New balance: \$0.00\n$PLEASE"),
            DateCase("amount due", "Amount due: £0.00\n$PLEASE"),
            DateCase("offener Betrag", "Offener Betrag: 0,00 €\nZahlbar bis 29.01.2027"),
            DateCase("Rechnungsbetrag", "Rechnungsbetrag: 0,00 €\nZahlbar bis 29.01.2027"),
            DateCase("montant", "Montant à payer : 0,00 €\nÀ payer avant le 29/01/2027"),
            DateCase("currency after", "Amount due: 0 CHF\n$PLEASE"),
            DateCase("brought forward", "Balance brought forward: 0.00\n$PLEASE", DUE),
            DateCase("previous", "Previous balance: 0.00\n$PLEASE", DUE),
            DateCase("VAT", "VAT 0.00\n$PLEASE", DUE),
            DateCase("not zero", "Amount due: 0.50\n$PLEASE", DUE),
        )

    @Test
    fun sentencesAboutThisBill() =
        check(
            DateCase("invoice paid", "Invoice paid\n$PLEASE"),
            DateCase("already", "Your bill of £61.00 has already been paid. $PLEASE"),
            DateCase("nothing to pay", "There is nothing for you to pay. $PLEASE"),
            DateCase("TWINT", "Sie haben bereits per TWINT bezahlt. Zahlbar bis 29.01.2027."),
            DateCase("eingegangen", "Ihre Zahlung ist bei uns eingegangen. Zahlbar bis 29.01.2027."),
            DateCase("ricevuto", "Abbiamo ricevuto il pagamento. Scadenza fattura: 29/01/2027."),
            DateCase("asked again", "Abbiamo ricevuto il pagamento. Pagare entro il 29/01/2027.", DUE),
            DateCase("last payment", "Abbiamo ricevuto il suo ultimo pagamento. Pagare entro il 29/01/2027.", DUE),
            DateCase("letzte", "Ihre letzte Zahlung ist bei uns eingegangen. Zahlbar bis 29.01.2027.", DUE),
            DateCase(
                "late fee",
                "Invoices paid late cost more. Invoice paid after 29 January costs more. $PLEASE",
                DUE,
            ),
        )

    @Test
    fun aPaidBillIsPaidWhateverDueDateItStillPrints() =
        check(
            *listOf(
                "Invoice INV-0042 was paid on January 10, 2027.",
                "Paid in full.",
                "La facture 42 a été réglée.",
                "Die Rechnung RE-2027-0042 wurde bezahlt.",
                "La fattura 12 è stata pagata.",
                "Amount remaining: $0.00",
                "Restbetrag: 0,00 EUR",
                "Reste à payer : 0,00 €",
                "Restano da pagare: 0,00 €",
                "Offener Betrag: 0,00 CHF",
                "Solde à payer : 0,00 €",
                "The money for invoice 2027-003 arrived this morning.",
                "Saldo da pagare: 0,00 €",
            ).map { tuesday(it, "$it\nDue date: January 29, 2027") }.toTypedArray(),
        )

    @Test
    fun aReceiptThatMayTakeADayIsNoDoubtAboutThePayment() =
        check(
            mail("Invoice", "$PRINTED\nYour receipt may take a day. This invoice has been paid."),
            mail("Invoice", "Amount due: £84.17\n$PRINTED\nThere is nothing to pay."),
        )

    @Test
    fun aZeroOrAPartBesideAnOpenAmountLeavesTheBill() =
        check(
            *listOf(
                "Past due balance: $0.00\nAmount due: $79.99",
                "Previous balance: $0.00\nPlease pay CHF 80.",
                "We've received your payment of £20 for your invoice, but £64.17 is still open.",
                "Invoice 1021 was paid in part. Remaining balance: CHF 40.00",
            ).map { tuesday(it, "$it\nDue date: January 29, 2027", DUE) }.toTypedArray(),
        )

    @Test
    fun aPaymentInAnotherCurrencyPaysNothing() =
        check(
            tuesday("pounds", "Total: £100.00\nAmount paid: €100.00\nDue date: January 29, 2027", DUE),
            tuesday("francs", "Total: CHF 120.00\nMontant payé: 120,00 €\nDue date: January 29, 2027", DUE),
            tuesday(
                "went through",
                "Amount due: £100.00\nDue date: January 29, 2027\nYour payment of €100.00 went through.",
                DUE,
            ),
            tuesday("same", "Total: CHF 100.00\nBezahlt: 100,00 CHF\nDue date: January 29, 2027"),
        )

    @Test
    fun aLineThatSaysNotPaidKeepsItsBill() =
        check(
            tuesday("noch nicht", "Total: CHF 100.00\nNoch nicht bezahlt: CHF 100.00\nDue date: January 29, 2027", DUE),
            tuesday("nicht", "Total: CHF 100.00\nNicht bezahlt: CHF 100.00\nDue date: January 29, 2027", DUE),
        )

    @Test
    fun anInstalmentDueOnADayIsAskedFor() =
        check(
            mail(
                "Zahlung erhalten",
                "Wir haben Ihre Zahlung erhalten. Die nächste Rate von CHF 142.00 ist am 26. Februar 2027 fällig.",
                "Due 2027-02-26",
            ),
        )

    @Test
    fun aPaymentOfLessThanTheSumAskedForLeavesTheBill() =
        check(
            mail(
                "Receipt after",
                "We have received your payment of £20.00 for this invoice.\nBalance due: £80.00\n$PRINTED",
                DUE,
            ),
            mail(
                "Receipt before",
                "Amount due: £100.00\nWe received your payment of £20 for this bill.\n$PRINTED",
                DUE,
            ),
            mail("Scheduled", "Amount due: £100.00\nYour payment of £10 is scheduled.\n$PRINTED", DUE),
            mail(
                "Asked below",
                "We received your payment of £20.00 for your invoice.\nPlease pay the balance of £80.00 by 29 January.",
                DUE,
            ),
            mail("No sum", "We have received your payment for this invoice.\nBalance due: £80.00\n$PRINTED", DUE),
            mail(
                "Rechnung 42",
                "Wir haben Ihre Zahlung für diese Rechnung erhalten: CHF 20.00.\nOffener Betrag: CHF 80.00\n" +
                    "Zahlbar bis: 29.01.2027",
                DUE,
            ),
            mail("In full", "Amount due: £84.00\nWe received your payment of £84.00 for this invoice.\n$PRINTED"),
        )

    @Test
    fun anotherMonthsReceiptLeavesTheBillAskedFor() {
        val asked = "Montant à payer : 120,00 €\nÉchéance : 29/01/2027"
        check(
            mail("Facture de janvier", "La facture de décembre est réglée.\n$asked", DUE),
            mail("Facture de janvier ", "La facture de janvier est réglée.\n$asked"),
        )
    }

    @Test
    fun aReceiptForAnotherNumberLeavesTheBillOfTheSubject() {
        fun takesBack(
            subject: String,
            text: String,
        ) = withdrawals(subject, listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Due }

        assertFalse(takesBack("Re: Invoice 2041", "We have received your payment for invoice 1999."))
        assertFalse(takesBack("Re: Rechnung 2041", "Wir haben Ihre Zahlung für Rechnung 1999 erhalten."))
        assertTrue(takesBack("Re: Invoice 2041", "We have received your payment for invoice 2041."))
    }

    @Test
    fun aReplyThatSaysSomethingIsStillOwedLeavesTheDeadline() {
        fun takesBack(text: String) =
            withdrawals("School trip", listOf(text), LocalDate(2027, 1, 20)).any { it.kind == DateKind.Due }

        assertFalse(takesBack("Thank you for your payment. Unfortunately it was £10.00 short."))
        assertFalse(takesBack("We have received your payment for the trip. The form is still missing."))
        assertFalse(takesBack("Your refund for the lamp has been paid. Invoice 1021 has nothing to do with it."))
        assertTrue(takesBack("We have received your payment for the trip. Thank you."))
    }

    @Test
    fun anEarlierBillsBlockMayHaveManyRows() =
        check(
            DateCase(
                "four rows",
                "Previous invoice\nDate: 29 December\nTotal: CHF 80.00\nPayment method: card\nStatus: Paid\n" +
                    "Due date: 29 January 2027",
                DUE,
            ),
        )
}

private fun paid(
    subject: String,
    expected: String = "",
): DateCase = DateCase(subject, PRINTED, expected, subject)
