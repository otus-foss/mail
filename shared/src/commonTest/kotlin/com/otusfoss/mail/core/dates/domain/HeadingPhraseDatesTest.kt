package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.data.htmlToText
import kotlin.test.Test

/** A heading that says what its column's day is for counts, also when no list of headings holds it. */
class HeadingPhraseDatesTest {
    @Test
    fun aHeadingIsReadAsALabelWouldBe() =
        check(
            DateCase(
                "English",
                table("Plan|Next charge on|Price", "Swiss XL|1 February 2027|39.90"),
                "Renewal 2027-02-01",
                subject = "Your subscription",
            ),
            DateCase(
                "German",
                table("Ihr Abo|Verlängert sich am|Preis pro Monat", "Swiss XL|01.02.2027|Fr. 39.90"),
                "Renewal 2027-02-01",
                subject = "Ihr Abo",
            ),
            DateCase(
                "French",
                table("Forfait|Se renouvelle le|Prix", "Swiss XL|1er février 2027|39,90"),
                "Renewal 2027-02-01",
                subject = "Votre abonnement",
            ),
            DateCase(
                "Italian",
                table("Piano|Si rinnova il|Prezzo", "Swiss XL|1 febbraio 2027|39,90"),
                "Renewal 2027-02-01",
                subject = "Il tuo abbonamento",
            ),
            DateCase("a day that says nothing", table("Plan|Changed on|Price", "Swiss XL|1 February 2027|39.90")),
        )

    @Test
    fun aHeadingThatSpansRowsKeepsTheColumnsUnderIt() =
        check(
            DateCase(
                "two heading rows",
                (
                    "<table><tr><th rowspan=2>Invoice</th><th colspan=2>Dates</th></tr>" +
                        "<tr><th>Issued</th><th>Due date</th></tr>" +
                        "<tr><td>88213</td><td>8 January 2027</td><td>29 January 2027</td></tr></table>"
                ).htmlToText(markCells = true),
                "Due 2027-01-29",
            ),
        )
}
