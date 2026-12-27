package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val PLEASE = "Please pay by 29 January."
private const val VISIT = "Your appointment is on 29 January."
private const val VISITED = "Event 2027-01-29"

/** What silences a date must be about this bill or this visit. */
class SilencingDatesTest {
    @Test
    fun otherPaymentsKeepTheDueDate() =
        check(
            DateCase("last month", "Thank you for your payment of last month. $PLEASE", DUE),
            DateCase("last bill", "Your last bill of £50 was paid by Direct Debit. $PLEASE", DUE),
            DateCase("a statement line", "Payment received - thank you -£50.00\n$PLEASE", DUE),
            DateCase("a late fee", "A late fee applies to invoices paid on or after 11 February. $PLEASE", DUE),
            DateCase("our property", "Goods remain our property until paid in full. $PLEASE", DUE),
            DateCase("a deposit", "Your deposit was paid. The balance is due on 29 January.", DUE),
            DateCase("shipping", "Die Ware wird nach Zahlungseingang versendet. Zahlbar bis 29.01.2027.", DUE),
            DateCase(
                "interest",
                "Bei verspätetem Zahlungseingang wird ein Zins belastet. Zahlbar bis 29.01.2027.",
                DUE,
            ),
            DateCase("outstanding", "Leider steht Ihr Zahlungseingang noch aus. Zahlbar bis 29.01.2027.", DUE),
            DateCase("as receipt", "Dieser Beleg gilt als Quittung. Zahlbar bis 29.01.2027.", DUE),
        )

    @Test
    fun thisBillPaidSilencesIt() =
        check(
            DateCase("this invoice", "This invoice has been paid. $PLEASE"),
            DateCase("your invoice", "Your invoice was paid. $PLEASE"),
            DateCase("Ihre Rechnung", "Ihre Rechnung wurde bezahlt. Zahlbar bis 29.01.2027."),
            DateCase("status", "Status: Paid\n$PLEASE"),
            DateCase("nothing left", "Balance due: \$0.00\n$PLEASE"),
            DateCase("dankend", "Betrag dankend erhalten. Zahlbar bis 29.01.2027."),
            DateCase("facture", "Facture payée. À payer avant le 29/01/2027."),
            DateCase("the subject", "Due date: 29 January 2027", subject = "Payment received, thank you"),
        )

    @Test
    fun houseRulesCallNothingOff() =
        check(
            DateCase("24 Stunden", "$VISIT Termine, die nicht 24 Stunden vorher storniert werden, kosten.", VISITED),
            DateCase("notice", "$VISIT Appointments cancelled with less than a day of notice are charged.", VISITED),
            DateCase("any", "$VISIT Any visit that is cancelled late is charged.", VISITED),
            DateCase("once", "$VISIT Once it is cancelled, the fee is lost.", VISITED),
            DateCase("müssen Sie", "$VISIT Müssen Sie stornieren, wird eine Gebühr verrechnet.", VISITED),
            DateCase("wird nicht", "$VISIT Wird ein Termin nicht abgesagt, verrechnen wir ihn.", VISITED),
            DateCase("muss", "$VISIT Der Termin muss abgesagt werden, wenn Sie verhindert sind.", VISITED),
            DateCase("si le", "$VISIT Si le rendez-vous est annulé, des frais sont facturés.", VISITED),
            DateCase("se l'", "$VISIT Se l'appuntamento è annullato, si paga.", VISITED),
            DateCase("office moved", "$VISIT Our office has moved.", VISITED),
            DateCase("we moved", "$VISIT We have moved to a new building.", VISITED),
            DateCase("Praxis", "$VISIT Unsere Praxis ist umgezogen.", VISITED),
            DateCase("muss leider", "$VISIT Er muss leider abgesagt werden."),
            DateCase("moved visit", "$VISIT Your appointment at our practice has been moved."),
        )

    @Test
    fun aReportOfThisCancellationIsNoRule() =
        check(
            DateCase("after a request", "Your appointment on 29 January has been cancelled after your request."),
            DateCase("less than", "Your appointment on 29 January was cancelled less than an hour ago."),
            DateCase("Stunden", "Ihr Termin am 29.01.2027 wurde vor wenigen Stunden storniert."),
            DateCase("we did it", "After reviewing your request, we cancelled your appointment on 29 January."),
            DateCase(
                "a rule with your",
                "$VISIT Once your appointment has been cancelled, the fee is lost.",
                VISITED,
            ),
        )

    @Test
    fun afterCancellingKeepsThePlan() =
        check(
            DateCase(
                "access",
                "Your plan renews on 29 January. After your subscription has been cancelled, you keep access.",
                "Renewal 2027-01-29",
            ),
        )

    @Test
    fun aDiscountThatIsDeniedOrAlreadyTakenIsNoOffer() =
        check(
            DateCase("ohne Skonto", "Zahlbar bis 29.01.2027 ohne Skonto.", DUE),
            DateCase("after discount", "Your total after the 10% discount is £90.00, due on 29 January 2027.", DUE),
            DateCase("après remise", "Après remise, 90,00 € sont à payer avant le 29/01/2027.", DUE),
            DateCase("nach Rabatt", "Nach Abzug von 10% Rabatt bitten wir um Zahlung bis 29.01.2027.", DUE),
            DateCase("for paying early", "Pay by 29 January 2027 and get a 2% discount."),
        )
}
