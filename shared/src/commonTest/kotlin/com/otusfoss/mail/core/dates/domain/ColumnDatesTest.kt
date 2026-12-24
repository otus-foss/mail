package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A table read cell by cell must not hand a label the date of another one. */
class ColumnDatesTest {
    @Test
    fun allLabelsFirst() =
        check(
            DateCase("two columns", "Date\nAmount\nDue date\n20.01.2027\nCHF 84.60\n19.02.2027"),
            DateCase("a date label above", "Invoice date\nDue date\n20.01.2027\n19.02.2027"),
            DateCase("a date label above, one value", "Datum\nZahlbar bis\n20.01.2027"),
        )

    @Test
    fun labelThenValue() =
        check(
            DateCase(
                "in turn",
                "Invoice date\n20.01.2027\nDue date\n19.02.2027\nAmount\nCHF 84.60",
                "Due 2027-02-19",
            ),
            DateCase(
                "a name above",
                "Customer\nJane Example\nDue date\n19.02.2027\nAmount\nCHF 84.60",
                "Due 2027-02-19",
            ),
        )

    @Test
    fun aStaySetOutInTurnStartsOnItsFirstDay() =
        check(
            stay("English", "Hotel\nThe Larches\nCheck-in\n12 March 2027\nCheck-out\n15 March 2027"),
            stay("German", "Hotel\nZur Linde\nAnreise\n12. März 2027\nAbreise\n15. März 2027"),
            stay("French", "Hôtel\nLes Tilleuls\nArrivée\n12 mars 2027\nDépart\n15 mars 2027"),
            stay("Italian", "Hotel\nI Tigli\nArrivo\n12 marzo 2027\nPartenza\n15 marzo 2027"),
        )

    private fun stay(
        rule: String,
        lines: String,
    ) = DateCase(rule, lines, "Event 2027-03-12", subject = "Booking")
}

/**
 * A header row ends in a word such as "bis", which is no sentence that was wrapped. Its dates are
 * read under the headings of dates in their order.
 */
class HeaderRowDatesTest {
    @Test
    fun aHeaderRowOverItsValues() {
        val values = "20.01.2027 77 84.60 19.02.2027"
        check(
            DateCase(
                "German",
                "Rechnungsdatum Kunden-Nr. Rechnungsnummer Betrag Zahlbar bis\n$values",
                "Due 2027-02-19",
            ),
            DateCase("short German", "Datum Betrag Zahlbar bis\n20.01.2027 84.60 19.02.2027", "Due 2027-02-19"),
            DateCase("English", "Date Invoice no. Total Due\n20/01/2027 77 84.60 19/02/2027", "Due 2027-02-19"),
            DateCase("terms", "Invoice date Terms Amount due Payment due\n20 January 2027 30 84.60 19 February 2027"),
            DateCase("French", "Date de la facture Numéro de client Montant À régler avant le\n$values"),
            DateCase("Italian", "Data della fattura Numero cliente Importo Da pagare entro\n$values"),
            DateCase("renewal", "Date du contrat Numéro d'abonnement Montant Se renouvelle le\n$values"),
            DateCase(
                "one date and an amount",
                "Rechnungsdatum Kunden-Nr. Rechnungsnummer Zahlbar bis\n20.01.2027 84.60",
            ),
        )
    }

    @Test
    fun aWrappedSentenceStillJoins() =
        check(
            DateCase(
                "wrapped",
                "Bitte überweisen Sie den offenen Betrag auf unser Konto bis zum\n29. Januar 2027 mit der Referenz.",
                "Due 2027-01-29",
            ),
        )

    @Test
    fun valuesWithWordsAfterThem() =
        check(
            DateCase("or earlier", "Date of supply\nDue date\n25 January 2027\n24 February 2027 or earlier"),
            DateCase("in brackets", "Kunde seit\nFällig am\n25.01.2027\n24.02.2027 (30 Tage)"),
        )

    @Test
    fun aRowOfAnotherTableLeavesTheLabelBelowIt() =
        check(mail("Your invoice", "Now\tBefore\n\tRoom 4\nDue date: 12 February 2027", "Due 2027-02-12"))
}
