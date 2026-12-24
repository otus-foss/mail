package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** German mails that an outside check read wrongly or missed. */
class GermanCheckMailsTest {
    @Test
    fun mailsThatWereMissed() =
        check(
            tuesday(
                "rsvp",
                """
                Liebe Freunde

                Ich werde 60 und möchte das mit euch feiern!

                Samstag, 27. Februar 2027, ab 18 Uhr
                Restaurant Sonne, Musterdorf

                Bitte gebt mir bis 31. Januar 2027 Bescheid, ob ihr dabei seid.

                Geschenke braucht es keine, bringt gute Laune mit.

                Herzlich
                Ruedi
                """.trimIndent(),
                "Due 2027-01-31, Event 2027-02-27 18:00",
                subject = "Einladung zum 60. Geburtstag",
            ),
            tuesday(
                "trial",
                """
                Hi Tobias,

                deine kostenlose Testphase von Planwerk endet am 19. Januar 2027.

                Danach wird dein Tarif kostenpflichtig (9,00 € pro Monat). Wenn du Planwerk nicht weiter nutzen willst, kündige bitte vorher.

                Dein Planwerk-Team
                """.trimIndent(),
                "TrialEnd 2027-01-19",
                subject = "Deine Testphase endet bald",
            ),
            tuesday(
                "train",
                """
                Guten Tag Tobias Lang,

                vielen Dank für Ihre Buchung. Hier sind Ihre Reisedaten.

                Auftragsnummer: 830012345678

                Hinfahrt am 06.02.2027
                08:32 Musterstadt Hbf - 12:47 Berlin Hbf
                ICE 1000, Wagen 7, Platz 52

                Ihr Ticket finden Sie im Anhang und in der App.

                Gute Reise!
                Beispielbahn
                """.trimIndent(),
                "Event 2027-02-06 08:32",
                subject = "Ihre Fahrkarte Musterstadt - Berlin",
            ),
            tuesday(
                "flight",
                """
                Guten Tag Frau Lind,

                Ihr Flug ist gebucht.

                Buchungscode: XK29LM

                Abflug: Freitag, 16. April 2027, 11:35 Uhr, Zürich (ZRH)
                Ankunft: Freitag, 16. April 2027, 13:05 Uhr, Hamburg (HAM)
                Flug XA 1052

                Der Online-Check-in öffnet 24 Stunden vor Abflug.

                Example Air
                """.trimIndent(),
                "Event 2027-04-16 11:35",
                subject = "Buchungsbestätigung XK29LM",
            ),
            tuesday(
                "concert",
                """
                Hallo Jana,

                vielen Dank für deine Bestellung! Deine Tickets sind da.

                Papierlaternen - Tour 2027
                Samstag, 20. März 2027, 20:00 Uhr (Einlass 19:00 Uhr)
                Stadthalle Musterstadt

                2 x Stehplatz, 49,90 €

                Die Tickets findest du im Anhang. Bitte zeig sie am Einlass auf deinem Handy vor.

                Ticketstube
                """.trimIndent(),
                "Event 2027-03-20 20:00",
                subject = "Deine Tickets für Papierlaternen",
            ),
            tuesday(
                "technician",
                """
                Guten Tag Frau Keller

                Der Techniker besucht Sie am Dienstag, 26. Januar 2027 zwischen 08:00 und 12:00 Uhr.

                Bitte sorgen Sie dafür, dass der Zugang zum Keller frei ist.

                Freundliche Grüsse
                Bergnetz Installationsservice
                """.trimIndent(),
                "Event 2027-01-26 08:00 240m",
                subject = "Ihr Techniker kommt",
            ),
            tuesday(
                "library",
                """
                Guten Tag

                Sie haben folgende Medien ausgeliehen:

                Der stille Hafen / Amsel, R.
                Rückgabe bis: 02.02.2027

                Brot backen / Holm, T.
                Rückgabe bis: 02.02.2027

                Verlängern können Sie online in Ihrem Konto.

                Stadtbibliothek Musterstadt
                """.trimIndent(),
                "Due 2027-02-02",
                subject = "Ausleihbestätigung Stadtbibliothek",
            ),
            tuesday(
                "event registration",
                """
                Guten Tag Frau Roth

                Vielen Dank für Ihre Anmeldung zum Infoabend Weiterbildung. Wir haben für Sie einen Platz reserviert.

                Donnerstag, 4. Februar 2027, 18:00 Uhr
                Schule für Gestaltung Musterstadt, Raum 204

                Falls Sie nicht teilnehmen können, melden Sie sich bitte ab.

                Freundliche Grüsse
                Sekretariat Weiterbildung
                """.trimIndent(),
                "Event 2027-02-04 18:00",
                subject = "Anmeldebestätigung: Infoabend Weiterbildung",
            ),
            tuesday(
                "job interview",
                """
                Liebe Selma

                Deine Bewerbung hat uns gefallen und wir möchten dich gerne kennenlernen.

                Wir laden dich zum Vorstellungsgespräch am Mittwoch, 20. Januar 2027 um 14:30 Uhr in unserem Büro an der Beispielstrasse 12 ein.

                Bis bald
                Fenja, Exampleworks AG
                """.trimIndent(),
                "Event 2027-01-20 14:30",
                subject = "Einladung zum Vorstellungsgespräch",
            ),
            tuesday(
                "membership fee",
                """
                Liebe Mitglieder

                Wie jedes Jahr dürfen wir euch um den Mitgliederbeitrag bitten. Er beträgt CHF 60 für Einzelmitglieder und CHF 100 für Familien.

                Bitte überweist den Beitrag bis Ende Februar, spätestens bis 28. Februar 2027.

                Vielen Dank für eure Unterstützung!

                Turnverein Musterdorf
                Die Kassierin
                """.trimIndent(),
                "Due 2027-02-28",
                subject = "Mitgliederbeitrag 2027",
            ),
            tuesday(
                "kids club",
                """
                Hallo zusammen

                fürs Fest brauchen wir noch Kuchen. Wer einen backen kann, trägt sich bitte bis Sonntag, 7. Februar 2027 in die Liste ein.

                Danke euch!
                Der Elternrat
                """.trimIndent(),
                "Due 2027-02-07",
                subject = "Kuchenbuffet am Sommerfest",
            ),
        )
}
