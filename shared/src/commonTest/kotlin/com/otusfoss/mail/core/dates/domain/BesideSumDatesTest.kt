package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.data.htmlToText
import kotlin.test.Test

/** Bills set out as tables: a bare limit word beside a sum, and columns that head their day. */
class BesideSumDatesTest {
    @Test
    fun aBareLimitUnderASumHeadsTheDayToPayBy() =
        check(
            mail("Bolletta", rows("Totale da pagare|103,15 €", "Entro il|24 maggio 2027"), "Due 2027-05-24"),
            mail("Rechnung", rows("Zu zahlen|CHF 103.15", "Bis|24. Mai 2027"), "Due 2027-05-24"),
            mail("Facture", rows("Total à payer|103,15 €", "Avant le|24 mai 2027"), "Due 2027-05-24"),
            mail("Opening hours", rows("Entry|free", "By|24 May 2027")),
        )

    @Test
    fun aBareLimitColumnBesideASumHeadsItsValue() =
        check(
            mail("Your bill", rows("Pay this amount|By|After that", "$ 88.40|22 May 2027|$ 92.82"), "Due 2027-05-22"),
            mail("Our concert", rows("Music|By|Where", "Quartet|22 May 2027|Hall")),
        )

    @Test
    fun aCellThatListsDaysNamesNoOne() =
        check(
            mail(
                "Toll invoice",
                rows("Travel dates|Due date|Total", "June 2, 4 and 11|July 5, 2027|$12.25"),
                "Due 2027-07-05",
            ),
        )

    @Test
    fun aLibrarysHeadingToHandBackBy() =
        check(
            mail(
                "Médiathèque",
                rows("Titre|À rendre le", "Le Phare|23 mai 2027", "Nocturnes|23 mai 2027"),
                "Due 2027-05-23",
            ),
        )

    @Test
    fun ofSeveralOpenRowsTheEarliestDayCounts() =
        check(
            mail(
                "Invoice",
                rows("Amount to pay|By|Status", "£23.50|15 March 2027|Open", "£47.00|12 March 2027|Open"),
                "Due 2027-03-12",
            ),
            mail(
                "Your invoice",
                rows("Amount to pay|By|Status", "£23.50|12 March 2027|Paid", "£47.00|15 March 2027|Open"),
                "Due 2027-03-15",
            ),
        )

    @Test
    fun moneyPaidBackPaidAlreadyOrOfZeroIsNotToPay() =
        check(
            mail("Your refund", rows("Refund amount|By", "£100.00|12 March 2027")),
            mail("Refund", rows("Refund amount|£100.00", "By|12 March 2027")),
            mail("Nothing owed", rows("Amount to pay|By", "£0.00|12 March 2027")),
            mail("Receipt", rows("Amount paid|£100.00", "By|12 March 2027")),
        )

    private fun rows(vararg rows: String): String =
        rows
            .joinToString("", "<table>", "</table>") { row ->
                row.split("|").joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
            }.htmlToText(markCells = true)
}
