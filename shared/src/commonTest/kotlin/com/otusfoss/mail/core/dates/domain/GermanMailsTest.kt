package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

class GermanMailsTest {
    @Test
    fun aDunningLetterWithAFirstDateInThePast() =
        check(
            DateCase(
                "Mahnung",
                """
                Sehr geehrte Frau Keller,

                unsere Rechnung Nr. 2026-4471 vom 10.12.2026 war am 09.01.2027 fällig. Leider konnten wir
                noch keinen Zahlungseingang feststellen.

                Rechnungsbetrag    CHF 240.00
                Mahngebühr         CHF 20.00
                Total offen        CHF 260.00

                Bitte überweisen Sie den Betrag bis zum 29.01.2027 auf unser Konto. Sollten Sie bereits
                bezahlt haben, betrachten Sie dieses Schreiben als gegenstandslos.

                Freundliche Grüsse
                Schreinerei Holzmann AG

                Holzmann AG, Werkstrasse 7, 8400 Winterthur, Tel. 052 555 01 23. Es gelten unsere AGB vom 01.01.2025.
                """.trimIndent(),
                "Due 2027-01-29",
                subject = "1. Mahnung zur Rechnung 2026-4471",
            ),
        )

    @Test
    fun aPhoneContractThatRenews() =
        check(
            DateCase(
                "Handyvertrag",
                """
                Guten Tag Herr Brunner

                Ihr Mobilvertrag läuft seit dem 3. Februar 2026. Er verlängert sich automatisch um ein
                weiteres Jahr am 3. Februar 2027, wenn Sie nichts unternehmen.

                Abo                 Alpenmobil Flex
                Monatspreis         CHF 29.00
                Vertragsbeginn      03.02.2026
                Nächste Verlängerung    03.02.2027

                Möchten Sie das Abo nicht behalten? Sie können bis 30 Tage vorher kündigen.

                Freundliche Grüsse, Ihr Alpenmobil Team
                Alpenmobil, Postfach, 3000 Bern. Stand der Preise: 01.01.2027.
                """.trimIndent(),
                "Renewal 2027-02-03",
                subject = "Ihr Vertrag verlängert sich bald",
            ),
        )

    @Test
    fun aCancelledAppointment() =
        check(
            DateCase(
                "abgesagter Termin",
                """
                Liebe Frau Meier

                Ihr Termin am Freitag, 29. Januar 2027 um 14:30 Uhr muss leider verschoben werden.
                Unser Therapeut ist krank. Wir melden uns mit einem neuen Vorschlag.

                Praxis Sonnenfeld
                Termine können Sie bis 24 Stunden vorher kostenlos absagen.
                """.trimIndent(),
                subject = "Terminverschiebung",
            ),
        )
}
