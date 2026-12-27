package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** "Due" needs something that can be due. */
class SomethingDueDatesTest {
    @Test
    fun otherThingsAreDueToo() =
        check(
            DateCase("baby", "Your baby is due on 3 June 2027."),
            DateCase("version", "The next version is due on 29 January."),
            DateCase("results", "Exam results are due on 29 January."),
            DateCase("phone", "Your new phone is due 26 January 2027."),
            DateCase("an invoice", "Your invoice is due on 29 January.", DUE),
            DateCase("a label", "Due: 29 January 2027", DUE),
            DateCase("opening its line", "Fällig am 29.01.2027", DUE),
        )

    @Test
    fun moneyComingInIsNoBill() =
        check(
            DateCase("dividend", "A dividend of £40 is payable on 29 January."),
            DateCase("Dividende", "Die Dividende von CHF 40 ist zahlbar am 29.01.2027."),
            DateCase("pension", "Your pension payment is due on 29 January."),
            DateCase("processed", "Payments due on 29 January 2027 will be processed as normal."),
        )

    @Test
    fun offersAndRights() =
        check(
            DateCase("cancellation", "Cancellation deadline: 10 March 2027, after which full payment is taken."),
            DateCase("to extend", "Register by 10 February 2027 to extend it."),
            DateCase("to lock in", "Submit your details by 31 January 2027 to lock in this rate."),
            DateCase("nichts", "Schliessen Sie bis 29.01.2027 ab und zahlen Sie die ersten drei Monate nichts."),
            DateCase("um sich", "Zahlen Sie bis 29.01.2027 an, um sich den Platz zu sichern."),
            DateCase("an order's return", "Order 4411\nReturn by 24 February 2027"),
            DateCase("a library book", "Library book: return by 29 January.", DUE),
            DateCase("a course", "Register by 29 January for the pottery course.", DUE),
            DateCase("a deadline alone", "Deadline: 29 January"),
            DateCase("a deadline to pay", "Deadline: 29 January", DUE, "Please pay your fee"),
        )

    @Test
    fun jobAdverts() =
        check(
            DateCase("in the subject", "Deadline to apply: 29 January 2027", "", "Vacancy: baker"),
            DateCase("two words", "We have a vacancy. Send your CV.\nSubmit by 29 January 2027."),
            DateCase("Bewerbung", "Bewerbung bis spätestens 29.01.2027 einreichen.", "", "Offene Stelle"),
            DateCase("CV", "Inviare il CV entro il 29/01/2027.", "", "Offerta di lavoro"),
            DateCase("one word only", "Your bewerbung fee: please pay by 29 January.", DUE),
        )

    @Test
    fun anExpiryIsNoBill() =
        check(
            DateCase("a deposit elsewhere", "Il contratto ha scadenza il 28/02/2031. L'importo del deposito resta."),
            DateCase("patente", "La sua patente ha scadenza il 14 marzo 2027. Il pagamento è di 45 euro."),
            DateCase(
                "carta",
                "La carta che termina con 4417 ha scadenza il 31 marzo 2027.",
                subject = "Il tuo pagamento con carta",
            ),
            DateCase("same sentence", "La fattura ha scadenza il 29/01/2027.", DUE),
            DateCase("the line beside", "Importo 45 euro\nScadenza: 29/01/2027", DUE),
            DateCase("two lines away", "Importo 45 euro\nGentile cliente\nScadenza: 29/01/2027"),
        )

    @Test
    fun aBillForASurveyOrAnExtractionKeepsItsDay() =
        check(
            DateCase("survey", "Amount due: £480.00\nDue date: 29 January 2027", DUE, "Invoice: building survey"),
            DateCase(
                "extraction",
                "Importo da pagare: 140,00 €\nScadenza: 29/01/2027",
                DUE,
                "Fattura estrazione dente",
            ),
            DateCase("a draw", "Enter the prize draw: deadline to reply 29 January."),
        )

    @Test
    fun aMonthIsNoTenant() =
        check(
            DateCase("English", "February's rent is due on 29 January 2027.", DUE),
            DateCase("German", "Die Miete von Februar ist am 29. Januar 2027 fällig.", DUE),
            DateCase("another's", "Sarah's rent is due on 29 January 2027."),
        )

    @Test
    fun whatWasDueAndTheSendersOwnBillAreNoDeadline() =
        check(
            DateCase("French", "Votre facture était à régler avant le 29 janvier 2027."),
            DateCase("Italian", "La fattura era da pagare entro il 29 gennaio 2027."),
            DateCase("French own", "J'ai une facture à payer avant le 29 janvier 2027."),
            DateCase("Italian own", "Ho una bolletta da pagare entro il 29 gennaio 2027."),
            DateCase("German own", "Ich habe eine Rechnung, zahlbar bis 29. Januar 2027."),
            DateCase("English own", "I have a bill to pay by 29 January."),
        )

    @Test
    fun aDotAfterASumIsNoDayAndASumAfterADayIsNoCurrencyOfIt() =
        check(
            DateCase("amount", "Amount due: 29.01."),
            DateCase("francs", "Betrag fällig: Fr. 29.01."),
            DateCase("sum behind", "Fällig am 29.01. CHF 120.00", DUE),
        )
}
