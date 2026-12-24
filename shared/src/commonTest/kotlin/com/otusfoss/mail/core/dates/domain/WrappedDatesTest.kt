package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A sentence that a mail app broke in two, with its date on both sides of the break. */
class WrappedDatesTest {
    @Test
    fun aDateSplitByTheWrappingIsReadWhole() =
        check(
            DateCase(
                "English",
                "Thank you for looking after the allotment fees so promptly last year.\n" +
                    "Please pay this year's fee for plot number seventeen by Friday 29\n" +
                    "January 2027 so that the water can be turned on again in the spring.",
                "Due 2027-01-29",
            ),
            DateCase(
                "German",
                "Vielen Dank, dass Sie die Pacht im letzten Jahr so rasch bezahlt haben.\n" +
                    "Bitte überweisen Sie die Gartenpacht für Parzelle siebzehn bis zum 29.\n" +
                    "Januar 2027, damit wir das Wasser im Frühling wieder anstellen können.",
                "Due 2027-01-29",
            ),
            DateCase(
                "French",
                "Merci d'avoir réglé si vite la cotisation des jardins l'an dernier.\n" +
                    "Merci de régler la cotisation de la parcelle dix-sept avant le 29\n" +
                    "janvier 2027 pour que nous puissions rouvrir l'eau au printemps.",
                "Due 2027-01-29",
            ),
            DateCase(
                "Italian",
                "Grazie per aver pagato così presto la quota degli orti l'anno scorso.\n" +
                    "La preghiamo di pagare la quota della parcella diciassette entro il 29\n" +
                    "gennaio 2027, così possiamo riaprire l'acqua in primavera per tutti.",
                "Due 2027-01-29",
            ),
        )

    @Test
    fun rowsOfATableAreNotJoined() =
        check(
            DateCase(
                "a row under its heading",
                "Rechnungsdatum Kunden-Nr. Rechnungsnummer Betrag Zahlbar bis\n20.01.2027 77 84.60 19.02.2027",
                "Due 2027-02-19",
            ),
        )
}
