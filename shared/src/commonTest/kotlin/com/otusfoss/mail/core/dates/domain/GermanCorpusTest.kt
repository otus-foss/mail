package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What stands under a bill, none of which may hide its due date or give another. */
private val STOCK =
    listOf(
        "Sollten Sie den Betrag bereits überwiesen haben, betrachten Sie dieses Schreiben als gegenstandslos.",
        "Besten Dank für Ihre letzte Zahlung.",
        "Bei Zahlungsverzug verrechnen wir Mahngebühren von CHF 20.",
        "Bei verspäteter Zahlung behalten wir uns vor, die Leistung einzustellen.",
        "Bis zur vollständigen Bezahlung bleibt die Ware unser Eigentum.",
        "Einsprachen sind innert 10 Tagen schriftlich einzureichen.",
        "Bitte verwenden Sie für die Zahlung die angegebene Referenznummer.",
        "Ab dem 1. April 2027 gelten neue Tarife. Wir sind umgezogen.",
        "Diese E-Mail wurde am 20.01.2027 automatisch erstellt.",
    ).joinToString("\n")

private fun bill(
    subject: String,
    body: String,
    expected: String,
): DateCase = mail(subject, "$body\n$STOCK", expected)

/** Whole short mails as German senders write them, all arriving on Wednesday 20 January 2027. */
class GermanCorpusTest {
    @Test
    fun billsGiveTheirDueDate() =
        check(
            bill(
                "Ihre Stromrechnung",
                "Guten Tag\nIhre Rechnung für Dezember steht bereit.\nBetrag: CHF 84.60\n" +
                    "Zahlbar bis 19.02.2027\nSollten Sie bereits bezahlt haben, ist dieses Schreiben gegenstandslos.",
                "Due 2027-02-19",
            ),
            bill(
                "Rechnung 2041",
                "Rechnungsnummer\n2041\nRechnungsdatum\n20.01.2027\nZahlbar bis\n19.02.2027\nBetrag\nCHF 1'200.00",
                "Due 2027-02-19",
            ),
            bill(
                "Zahlungserinnerung",
                "Leider steht Ihr Zahlungseingang zur Rechnung vom 05.12.2026 noch aus.\n" +
                    "Bitte überweisen Sie den Betrag bis spätestens 29.01.2027.",
                "Due 2027-01-29",
            ),
            bill(
                "Ihre Telefonrechnung",
                "Vielen Dank für Ihre Zahlung im letzten Monat. Der neue Betrag von 49.00 Franken ist " +
                    "am 03.02.2027 fällig.",
                "Due 2027-02-03",
            ),
            bill(
                "Jahresbeitrag 2027",
                "Liebes Mitglied\nDer Jahresbeitrag beträgt CHF 90. Bitte zahle bis 28.02.2027.\nDein Verein",
                "Due 2027-02-28",
            ),
            bill(
                "Unterlagen für die Anmeldung",
                "Bitte reichen Sie das Formular bis am 29.01.2027 bei uns ein.\nFreundliche Grüsse",
                "Due 2027-01-29",
            ),
            bill(
                "Steuererklärung",
                "Die Frist zur Einreichung läuft bald ab.\nAbgabetermin: 31. März 2027",
                "Due 2027-03-31",
            ),
            bill(
                "Ihre Prämienrechnung",
                "Prämie für das erste Quartal: CHF 320.00\nFällig 01.02.2027\n" +
                    "Bei verspätetem Zahlungseingang wird ein Verzugszins belastet.",
                "Due 2027-02-01",
            ),
            bill(
                "Miete Februar",
                "Hallo zusammen, kurz zur Erinnerung: die Miete ist bis zum\n1. Februar auf das Konto zu überweisen. Gruss",
                "Due 2027-02-01",
            ),
            bill(
                "Ihre Rechnung",
                "Den Betrag von EUR 59,90 begleichen Sie bitte bis zum 5. Februar 2027. " +
                    "Die Ware bleibt bis zur vollständigen Bezahlung unser Eigentum.",
                "Due 2027-02-05",
            ),
        )

    @Test
    fun plansAndTrialsGiveTheirDay() =
        check(
            mail(
                "Dein Abo verlängert sich",
                "Dein Wolkenspeicher-Abo verlängert sich automatisch am 3. Februar 2027 für CHF 99.00.\n" +
                    "Du kannst jederzeit kündigen.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Ihr Abonnement",
                "Am 3. Februar 2027 verlängert sich Ihr Abo um ein weiteres Jahr.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Deine Mitgliedschaft",
                "Nächste Abbuchung: 01.02.2027\nBetrag: 12,99 €\nMitgliedschaft: Premium",
                "Renewal 2027-02-01",
            ),
            mail(
                "Deine Testphase",
                "Deine kostenlose Testphase endet am 29.01.2027. Danach kostet das Abo CHF 8 im Monat.",
                "TrialEnd 2027-01-29",
            ),
            mail(
                "Willkommen bei Fitly",
                "Schön, dass du da bist. Die Testphase läuft am 3. Februar 2027 ab.",
                "TrialEnd 2027-02-03",
            ),
        )

    @Test
    fun visitsGiveTheirDay() =
        check(
            mail(
                "Terminbestätigung",
                "Guten Tag\nIhr Termin am 29. Januar 2027 um 14 Uhr 30 ist reserviert.\n" +
                    "Müssen Sie absagen, melden Sie sich bitte 24 Stunden vorher.",
                "Event 2027-01-29 14:30",
            ),
            mail(
                "Deine Reservierung",
                "Wir freuen uns. Deine Reservierung für 2 Personen am Freitag, 29. Januar, um 19:00 Uhr " +
                    "ist bestätigt.",
                "Event 2027-01-29 19:00",
            ),
            mail(
                "Buchungsbestätigung Seehotel",
                "Anreise: 12.02.2027 ab 15 Uhr\nAbreise: 14.02.2027\nKostenlose Stornierung bis 10.02.2027.",
                "Event 2027-02-12 15:00",
            ),
            mail(
                "Erinnerung an Ihren Besuch",
                "Termin\n5. Februar 2027, 09:15 Uhr\nPraxis Beispiel, Musterweg 3",
                "Event 2027-02-05 09:15",
            ),
            mail(
                "Ihr Servicetermin",
                "Wir haben Ihren Wagen eingeplant. Termin: 03.02.2027, 08:00 Uhr\nBitte bringen Sie den Ausweis mit.",
                "Event 2027-02-03 08:00",
            ),
        )

    @Test
    fun ordersDeliveriesAndOffersGiveNothing() =
        check(
            mail(
                "Bestellbestätigung 55812",
                "Danke für deine Bestellung vom 20.01.2027.\nVoraussichtliche Lieferung: 26.01.2027.\n" +
                    "Du kannst die Artikel bis 25.02.2027 zurücksenden.",
            ),
            mail(
                "Deine Sendung ist unterwegs",
                "Deine Bestellung trifft bis spätestens 29. Januar 2027 bei dir ein.",
            ),
            mail(
                "Nur noch heute: 30 % Rabatt",
                "Bestellen Sie bis 25.01.2027 und sparen Sie 30 %. Das Angebot gilt bis 31.01.2027.",
            ),
            mail(
                "Unser Programm im Februar",
                "Am 5. Februar 2027 spielen drei Bands. Sichere dir jetzt deinen Platz.",
                fromList = true,
            ),
            mail(
                "Deine Treuepunkte",
                "Du hast 1250 Punkte. Sie verfallen am 31.03.2027.",
            ),
            mail(
                "Wir haben Betriebsferien",
                "Bitte beachten Sie: bis spätestens 29. Januar ist die Praxis geschlossen.",
            ),
            mail(
                "Ihre Anfrage",
                "Vielen Dank für Ihre Nachricht. Wir melden uns bis spätestens 29. Januar 2027 bei Ihnen.",
            ),
        )

    @Test
    fun noticesAndReceiptsGiveNothing() =
        check(
            mail(
                "Neue Nutzungsbedingungen",
                "Die neuen Bedingungen gelten ab dem 1. März 2027. Widersprechen Sie bis 01.03.2027, " +
                    "falls Sie nicht einverstanden sind.",
            ),
            mail(
                "Wartungsarbeiten",
                "Am 24.01.2027 sind wir von 02:00 bis 04:00 Uhr nicht erreichbar.",
            ),
            mail(
                "Bestätigung Ihrer Kündigung",
                "Ihr Abo wurde gekündigt und endet am 28.02.2027. Bis dahin können Sie alles nutzen.",
            ),
            mail(
                "Quittung zu Ihrer Zahlung",
                "Bezahlt am 19.01.2027. Betrag: CHF 12.90. Zahlbar bis 25.01.2027.",
            ),
            mail(
                "Ihre Rechnung 1021",
                "Rechnungsdatum 20.01.2027, zahlbar innert 30 Tagen\nTotal CHF 500.00",
            ),
            mail(
                "Ihre Rechnung",
                "Ihre Rechnung vom 20.01.2027 ist sofort fällig.",
            ),
            mail(
                "Terminabsage",
                "Ihr Termin am 29.01.2027 muss leider abgesagt werden.",
            ),
            mail(
                "Reiseversicherung",
                "Kostenlose Stornierung bis 05.03.2027, danach zahlen Sie 80 % des Preises.",
            ),
            mail(
                "Ihr Vertrag",
                "Versicherungsbeginn: 01.02.2027\nVertragsende: 31.12.2027\nDie Unterlagen liegen bei.",
            ),
        )
}
