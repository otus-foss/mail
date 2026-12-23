package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** An open bill keeps its day when what reads as paid speaks of another bill, or of another reader. */
class OpenBillDatesTest {
    private fun open(
        rule: String,
        body: String,
        day: String = "Due date: 29 January 2027",
        subject: String = "Your invoice 88213",
    ) = DateCase(rule, "Please find your invoice 88213 attached.\n\n$body\n\n$day", DUE, subject)

    @Test
    fun theLastBillHasABlockOfItsOwn() =
        check(
            open("paid on", "Last bill: £80.00\nPaid on: 14 December 2026\nThis bill: £84.12"),
            open("amount paid", "Last month\nAmount paid: £84.12\nThis month\nTotal: £84.12"),
            open("below this one", "This bill: £84.12\nPrevious invoice\nStatus: Paid"),
            open("German", "Letzte Rechnung: CHF 80.00\nBezahlt am: 14.12.2026\nDiese Rechnung: CHF 84.10"),
            open("French", "Dernière facture : 80,00 €\nPayée le : 14 décembre 2026\nCette facture : 84,10 €"),
            open("Italian", "Fattura precedente: 80,00 €\nPagata il: 14 dicembre 2026\nQuesta fattura: 84,10 €"),
        )

    @Test
    fun aPaidDayBeforeTheBillsDayOrBeforeWhatIsAsked() =
        check(
            open("before the bill's day", "Invoice date: 5 January 2027\nPaid on: 14 December 2026"),
            open("new money below", "Paid on: 14 December 2026\nThis invoice: £84.12"),
            open("a zero from before", "Saldo: CHF 0.00\nNeue Belastungen: CHF 84.10"),
        )

    @Test
    fun aWordForThoseWhoPaidAnswersItsQuestion() =
        check(
            open("English", "Already paid? Then there's nothing to pay and you can ignore this email."),
            open("German", "Schon bezahlt? Dann ist nichts mehr offen, die Rechnung ist beglichen."),
            open("French", "Déjà réglé ? Alors cette facture est réglée."),
            open("Italian", "Hai già pagato? Allora questa fattura è saldata."),
        )

    @Test
    fun aSubjectThatThanksForAnEarlierPayment() =
        check(
            open("last", "", subject = "Invoice 88213: thank you for your last payment"),
            open("a month's receipt", "", subject = "Rechnung 88213 und Quittung Dezember"),
            open("a month's thanks", "", subject = "Receipt for December and your new invoice"),
            DateCase(
                "May is a month",
                "Due date: 29 June 2027",
                "Due 2027-06-29",
                subject = "Receipt for May and your new invoice",
                arrived = "2027-06-01",
            ),
        )

    @Test
    fun aScheduledPaymentNeedsNothing() =
        check(
            DateCase("English", "Your payment is scheduled.\nPay from: Current account\nDue date: 29 January 2027"),
            DateCase("a transfer", "Your bank transfer of £84.12 has been set up.\nDue date: 29 January 2027"),
            DateCase("German", "Deine Zahlung ist vorgemerkt.\nFällig am: 29.01.2027"),
            DateCase("French", "Votre virement est programmé.\nÉchéance : 29/01/2027"),
            DateCase("Italian", "Il tuo bonifico è programmato.\nScadenza fattura: 29/01/2027"),
            DateCase("still asked", "Please pay by 29 January 2027.\nYour payment is scheduled to be due then.", DUE),
        )

    @Test
    fun aPaymentOfAPartOrOfAnotherBillLeavesThisOne() =
        check(
            open("a part", "We received your payment of £20 for this bill.\nRemaining balance: £64.17"),
            open("sums with spaces", "Total: CHF 1 250.00\nAmount paid: CHF 1 000.00"),
            open("the sum before", "We received your payment of £84.17. Amount due: £84.17."),
            open("another number", "Amount due: £84.17\nWe received your payment of £84.17 for invoice 88201."),
            open("another one cancelled", "Invoice 88212 has been cancelled.\nAmount due: £80.00"),
            open("this one not", "Your invoice was not cancelled."),
            open("nothing for one thing", "Amount due: £84.17\nThere is nothing to pay for delivery."),
        )

    @Test
    fun eachOfTwoBillsHasItsOwnStatus() =
        check(
            mail(
                "Your invoices",
                "Invoice 1 - Status: Paid\nDue date: 25 January 2027\n" +
                    "Invoice 2 - Status: Open\nPayment due upon receipt",
            ),
        )

    @Test
    fun whatIsDueOverAndOverNamesItsFirstDay() =
        check(
            DateCase("German", "Der Beitrag ist jeweils zum 15. eines Monats fällig, erstmals am 15.02.2027.", FIRST),
            DateCase("English", "The fee is due monthly, for the first time on 15 February 2027.", FIRST),
        )
}

private const val FIRST = "Due 2027-02-15"
