package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A value belongs to the heading of its own column, never to the only heading that is left. */
class TableCellDatesTest {
    @Test
    fun anEmptyOrDatelessCellGivesNothing() =
        check(
            DateCase("English", table("Invoice|Next reading|Due date", "88213|20 March 2027|")),
            DateCase("German", table("Rechnung|Fällig am|Lieferung", "88213|sofort|25.01.2027")),
            DateCase("French", table("Facture|Échéance|Livraison", "88213|à réception|25 janvier 2027")),
            DateCase("Italian", table("Fattura|Scadenza|Consegna", "88213||25 gennaio 2027")),
            DateCase("a row too short", table("Invoice|Next reading|Due date", "88213|20 March 2027")),
        )

    @Test
    fun theCellUnderTheHeadingIsRead() =
        check(
            DateCase(
                "English",
                table("Invoice|Contract signed|Due date", "88213|1 February 2027|29 January 2027"),
                "Due 2027-01-29",
            ),
            DateCase("German", table("Rechnung|Fällig am|Betrag", "88213|29.01.2027|84,60"), "Due 2027-01-29"),
            DateCase("French", table("Facture|Montant|Échéance", "88213|84,60|29 janvier 2027"), "Due 2027-01-29"),
            DateCase("Italian", table("Fattura|Scadenza|Importo", "88213|29 gennaio 2027|84,60"), "Due 2027-01-29"),
        )

    @Test
    fun aMonthInTheCellBeforeIsNoPartOfTheDate() =
        check(
            DateCase("January", table("Text|Fällig am|Betrag", "Miete Januar|29. Januar 2027|84,60"), "Due 2027-01-29"),
            DateCase("March", table("Text|Fällig am|Betrag", "Abo März|29. Januar 2027|84,60"), "Due 2027-01-29"),
            DateCase("French", table("Texte|Échéance|Montant", "Loyer mars|29 janvier 2027|84,60"), "Due 2027-01-29"),
            DateCase(
                "Italian",
                table("Testo|Scadenza|Importo", "Canone marzo|1° febbraio 2027|84,60"),
                "Due 2027-02-01",
            ),
        )

    @Test
    fun columnsOfPlainTextAreCells() =
        check(
            DateCase("tabs", "Invoice\tNext reading\tDue date\n88213\t\t29 January 2027", "Due 2027-01-29"),
            DateCase("spaces, one short", "Invoice    Next reading    Due date\n88213      20 March 2027"),
            DateCase("German", "Rechnung    Zählerstand    Fällig am\n88213       25.01.2027"),
            DateCase("French", "Facture    Relevé    Échéance\n88213      25 janvier 2027"),
            DateCase("Italian", "Fattura    Lettura    Scadenza\n88213      25 gennaio 2027"),
        )

    @Test
    fun theNewDayTakesThePlaceOfTheOld() =
        check(
            DateCase(
                "English",
                table("Invoice|Current due date|New due date", "88213|29 January 2027|12 February 2027"),
                "Due 2027-02-12",
            ),
            DateCase(
                "German",
                table("Rechnung|Bisher fällig am|Neu fällig am", "88213|29.01.2027|12.02.2027"),
                "Due 2027-02-12",
            ),
            DateCase(
                "French",
                table("Facture|Échéance actuelle|Nouvelle échéance", "88213|29 janvier 2027|12 février 2027"),
                "Due 2027-02-12",
            ),
            DateCase(
                "Italian",
                table("Fattura|Scadenza attuale|Nuova scadenza", "88213|29 gennaio 2027|12 febbraio 2027"),
                "Due 2027-02-12",
            ),
        )

    @Test
    fun aTripsDayAndTimeMayStandInTwoColumns() =
        check(
            DateCase(
                "French",
                table("Date|Départ|Arrivée|Vol", "samedi 27 février 2027|11:25 Genève|12:50 Porto|NV 220") +
                    "\nL'enregistrement ouvre avant le départ.",
                "Event 2027-02-27 11:25",
            ),
        )

    @Test
    fun aDueColumnOfAPlanIsNobodysDeadline() =
        check(
            DateCase("English", table("Milestone|Due|Owner", "Content freeze|2 April 2027|Mei")),
            DateCase("German", table("Meilenstein|Frist|Wer", "Inhaltsstopp|02.04.2027|Mei")),
            DateCase("French", table("Étape|Échéance|Qui", "Gel du contenu|2 avril 2027|Mei")),
            DateCase("Italian", table("Fase|Scadenza|Chi", "Blocco contenuti|2 aprile 2027|Mei")),
        )

    @Test
    fun aFeeOrARequestMakesTheColumnTheReaders() =
        check(
            DateCase("a fee", table("Course|Fee|Due date", "Pottery|£80|2 April 2027"), "Due 2027-04-02"),
            DateCase(
                "a request",
                "Please upload these.\n" + table("Document|Due date", "Proof|2 April 2027"),
                "Due 2027-04-02",
            ),
            DateCase(
                "German",
                "Bitte reichen Sie das ein.\n" + table("Unterlage|Frist", "Nachweis|02.04.2027"),
                "Due 2027-04-02",
            ),
        )

    @Test
    fun aSumToPayByADayFollowsItsStatusAndItsOwnCell() =
        check(
            mail("Your bill", table("Pay this amount|By|Status", "£88.40|22 May 2027|Paid")),
            mail("Your bill", table("Amount to pay|£84.17", "By|On receipt|Invoice date|20 January 2027")),
        )
}
