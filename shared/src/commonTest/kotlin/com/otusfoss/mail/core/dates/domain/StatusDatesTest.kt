package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A status speaks of its own row: a settled one goes, an open one beside it stays. */
class StatusDatesTest {
    @Test
    fun aNegatedOrOpenStatusKeepsTheRow() =
        check(
            DateCase("English", table("Invoice|Due date|Status", "88213|29 January 2027|Not paid"), "Due 2027-01-29"),
            DateCase("German", table("Rechnung|Fällig am|Status", "88213|29.01.2027|nicht bezahlt"), "Due 2027-01-29"),
            DateCase("French", table("Facture|Échéance|Statut", "88213|29 janvier 2027|non réglée"), "Due 2027-01-29"),
            DateCase("Italian", table("Fattura|Scadenza|Stato", "88213|29 gennaio 2027|Aperta"), "Due 2027-01-29"),
        )

    @Test
    fun aSettledRowGoesAlone() =
        check(
            DateCase(
                "English",
                table("Invoice|Due date|Status", "88200|25 January 2027|Complete", "88213|29 January 2027|Open"),
                "Due 2027-01-29",
            ),
            DateCase(
                "German",
                table("Rechnung|Fällig am|Status", "88200|25.01.2027|Erledigt", "88213|29.01.2027|Offen"),
                "Due 2027-01-29",
            ),
            DateCase(
                "French",
                table("Facture|Échéance|Statut", "88200|25 janvier 2027|Réglé", "88213|29 janvier 2027|Ouverte"),
                "Due 2027-01-29",
            ),
            DateCase(
                "Italian, a cell that is one word",
                table("Fattura|Scadenza|Esito", "88200|25 gennaio 2027|Pagato", "88213|29 gennaio 2027|-"),
                "Due 2027-01-29",
            ),
        )

    @Test
    fun aSettledItemDoesNotPayTheOpenOne() =
        check(
            DateCase(
                "English",
                "Invoice 1 - Status: Paid\nInvoice 2 - Status: Open\nDue date: 29 January 2027",
                "Due 2027-01-29",
            ),
            DateCase(
                "German",
                "Rechnung 1 - Status: Bezahlt\nRechnung 2 - Status: Offen\nZahlbar bis: 29.01.2027",
                "Due 2027-01-29",
            ),
            DateCase(
                "French",
                "Facture 1 - Statut : Payée\nFacture 2 - Statut : En attente\nÉchéance : 29 janvier 2027",
                "Due 2027-01-29",
            ),
            DateCase(
                "Italian",
                "Fattura 1 - Stato: Pagato\nFattura 2 - Stato: In sospeso\nScadenza: 29 gennaio 2027",
                "Due 2027-01-29",
            ),
            DateCase("a paid bill alone stays paid", "Status: Paid\nDue date: 29 January 2027"),
        )

    @Test
    fun aPartPaymentLeavesTheRowDue() =
        check(
            *listOf("Part paid", "Paid in part", "50% paid", "Zum Teil bezahlt", "Payée en partie")
                .map { status ->
                    DateCase(
                        status,
                        table("Invoice|Due date|Status", "88213|29 January 2027|$status", "88214|5 February 2027|Open"),
                        "Due 2027-01-29",
                    )
                }.toTypedArray(),
        )

    @Test
    fun aDashBeforeTheNextLabelEndsAStatus() =
        check(
            DateCase(
                "one line for each item",
                "Invoice 1 - Status: Paid - Due date: 29 January 2027\n" +
                    "Invoice 2 - Status: Open - Due date: 5 February 2027",
                "Due 2027-02-05",
            ),
        )
}
