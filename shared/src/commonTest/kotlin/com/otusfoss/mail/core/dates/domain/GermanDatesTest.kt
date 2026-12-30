package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val RENEWAL = "Renewal 2027-02-03"
private const val TRIAL = "TrialEnd 2027-02-01"

class GermanDatesTest {
    @Test
    fun dueDates() =
        check(
            DateCase("zahlbar bis", "Zahlbar bis 29. Januar 2027", DUE),
            DateCase("zahlbar am", "Der Betrag ist zahlbar am 29.01.2027.", DUE),
            DateCase("zu überweisen bis", "Zu überweisen bis: 29.1.2027", DUE),
            DateCase("fällig am", "Die Rechnung ist fällig am Freitag, den 29. Januar.", DUE),
            DateCase("fällig with colon", "Fällig: 29.01.27", DUE),
            DateCase("fällig after", "Der Betrag von CHF 84.60 ist am 29.01.2027 fällig.", DUE),
            DateCase("zahlbar after", "Bis 29.01. zahlbar.", DUE),
            DateCase("Zahlungsfrist", "Zahlungsfrist: 29. 1. 2027", DUE),
            DateCase("Zahlungsziel", "Zahlungsziel 29.01.", DUE),
            DateCase("without umlaut", "Faellig am 29.01.2027", DUE),
            DateCase("without umlaut or e", "Fallig am 29.01.2027", DUE),
            DateCase("bis spätestens", "Bitte melden Sie sich bis spätestens 29. Januar.", DUE),
            DateCase("Frist", "Frist: 29.01.2027", DUE),
            DateCase("Abgabetermin", "Abgabetermin ist der 29. Januar 2027.", DUE),
            DateCase("Anmeldeschluss", "Anmeldeschluss: Fr., 29.01.", DUE),
            DateCase("a verb and bis", "Bitte überweisen Sie den Betrag bis zum 29.01.2027.", DUE),
            DateCase("a verb after bis", "Bitte bis 29. Januar 2027 überweisen.", DUE),
            DateCase("money between", "Zahlbar bis CHF 1'200.– 29.01.2027", DUE),
            DateCase("a label over its date", "Fällig am\n29.01.2027", DUE),
            DateCase("an abbreviation", "Die Rechnung Nr. 4711 ist fällig am 29. Jan.", DUE),
            DateCase("a paid reminder", "Fällig am 29.01. Falls Sie bereits bezahlt haben, ignorieren.", DUE),
            DateCase("not yet paid", "Noch nicht bezahlt? Zahlbar bis 29.01.2027.", DUE),
        )

    @Test
    fun renewalsTrialsAndEvents() =
        check(
            DateCase("verlängert sich am", "Ihr Abo verlängert sich am 3. Februar.", RENEWAL),
            DateCase(
                "words between",
                "Der Vertrag verlängert sich automatisch um ein weiteres Jahr am 03.02.2027.",
                RENEWAL,
            ),
            DateCase("nächste Abbuchung", "Dein Tarif\nNächste Abbuchung: 03.02.2027", RENEWAL, "Dein Tarif"),
            DateCase("date first", "Am 3. Februar verlängert sich Ihre Mitgliedschaft.", RENEWAL),
            DateCase("Testphase endet", "Deine Testphase endet am 01.02.2027.", TRIAL),
            DateCase("Probeabo läuft bis", "Ihr Probeabo läuft bis 1. Februar.", TRIAL),
            DateCase("läuft am … ab", "Ihr Testzeitraum läuft am 01.02.2027 ab.", TRIAL),
            DateCase("endet … Testphase", "Am 1. Februar endet deine kostenlose Testphase.", TRIAL),
            DateCase("Ihr Termin am", "Ihr Termin am Freitag, 29.01.2027 um 14:30 Uhr", "Event 2027-01-29 14:30"),
            DateCase("Ihr Termin bei", "Ihr Termin bei Dr. Muster am 29.01., 14 Uhr.", "Event 2027-01-29 14:00"),
            DateCase(
                "a range",
                "Termin: 29. Januar von 14:30 bis 15:30 Uhr",
                "Event 2027-01-29 14:30 60m",
            ),
            DateCase(
                "Reservation für",
                "Ihre Reservation für 4 Personen am 29.01. um 19.00 Uhr ist bestätigt.",
                "Event 2027-01-29 19:00",
            ),
            DateCase("Anreise", "Anreise: 12.03.2027", "Event 2027-03-12"),
            DateCase("Veranstaltungsdatum", "Veranstaltungsdatum: 12. März", "Event 2027-03-12"),
            DateCase("Terminbestätigung", "Terminbestätigung für den Ölwechsel am 29.01.", "Event 2027-01-29"),
        )

    @Test
    fun nothing() =
        check(
            DateCase("no phrase", "Wir sehen uns am 29.01.2027."),
            DateCase("gültig bis", "Ihr Ticket ist gültig bis 29.01.2027."),
            DateCase("bis alone", "Unser Büro ist bis 29. Januar geschlossen."),
            DateCase("gültig bis with a verb", "Gültig bis 29.01., dann bitte einreichen."),
            DateCase("Probezeit", "Deine Probezeit endet am 01.02.2027."),
            DateCase("Buchungsdatum", "Buchungsdatum: 29.01.2027"),
            DateCase("a delivery", "Ihr Paket wird spätestens am 29.01. zugestellt."),
            DateCase("cancelling", "Kündigungsfrist ist spätestens am 29.01.2027."),
            DateCase("a refund", "Wir überweisen die Rückerstattung bis spätestens 29.01."),
            DateCase("two readings", "Fällig am 02/03/2027"),
            DateCase("wrong weekday", "Fällig am Montag, 29.01.2027"),
            DateCase("yearless and last week", "Fällig am 5. Januar."),
            DateCase("two columns", "Rechnungsdatum Fälligkeitsdatum\n15.01.2027 29.01.2027", "Due 2027-01-29"),
            DateCase("a range of days", "Zahlbar vom 25.01. bis 29.01."),
            DateCase("a billing period", "Bitte überweisen Sie den Beitrag für den Zeitraum bis 31.03.2027."),
            DateCase("an amount", "Fällig: CHF 29.10."),
            DateCase("an amount without sign", "Betrag fällig: 84.60."),
            DateCase("an end that runs on", "Ihr Vertrag verlängert sich bis zum 03.02.2028."),
            DateCase("an extension", "Wir haben Ihr Abo bis 03.02.2027 verlängert."),
            DateCase("when to cancel", "Ihr Abo verlängert sich, wenn Sie nicht am 03.02. kündigen."),
            DateCase("Angebot", "Unser Angebot: zahlbar bis 29.01."),
            DateCase("a phone number", "Frist: 044 123 29.01.45"),
            DateCase("the document's own date", "Die Rechnung vom 29.01.2027 ist fällig."),
        )
}
