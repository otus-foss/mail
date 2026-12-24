package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** "À 10 heures" is an hour, as "10h" is. Without the "à" it counts hours. */
class FrenchHourDatesTest {
    @Test
    fun anHourAfterAIsTheHour() =
        check(
            tuesday(
                "plain",
                "Nous vous confirmons le rendez-vous le mercredi 3 février 2027 à 10 heures.",
                "Event 2027-02-03 10:00",
            ),
            tuesday(
                "minutes",
                "Votre entretien aura lieu le jeudi 4 février 2027 à 14 heures 30.",
                "Event 2027-02-04 14:30",
            ),
            tuesday(
                "exact",
                "Votre consultation est confirmée le 5 février 2027 à 8 heures.",
                "Event 2027-02-05 08:00",
            ),
            tuesday("short", "Votre séance est fixée au 8 février 2027 à 9 heures.", "Event 2027-02-08 09:00"),
        )

    @Test
    fun anAmountOfHoursIsNone() =
        check(
            tuesday(
                "way",
                "Votre rendez-vous est confirmé le 3 février 2027. Nous sommes à 2 heures de Lyon.",
                "Event 2027-02-03",
            ),
            tuesday(
                "notice",
                "Votre rendez-vous est confirmé le 3 février 2027. Annulation jusqu'à 12 heures avant.",
                "Event 2027-02-03",
            ),
            tuesday(
                "length",
                "Votre rendez-vous est confirmé le 3 février 2027. Il dure pendant 10 heures.",
                "Event 2027-02-03",
            ),
            tuesday(
                "words",
                "Votre rendez-vous est confirmé le 3 février 2027 à dix heures.",
                "Event 2027-02-03",
            ),
        )
}
