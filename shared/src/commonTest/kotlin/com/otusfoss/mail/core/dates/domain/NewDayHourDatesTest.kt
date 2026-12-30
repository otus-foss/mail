package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** The new day of a moved visit takes the hour from the label under it. */
class NewDayHourDatesTest {
    @Test
    fun theHourUnderTheNewDayIsItsHour() =
        check(
            mail(
                "We've moved your appointment",
                "Your appointment has moved.\n" + table("New appointment|25 February 2027", "Time|2:00pm"),
                "Event 2027-02-25 14:00",
            ),
            mail(
                "Termin verschoben",
                "Ihr Termin wurde verschoben.\nNeuer Termin: 25. Februar 2027\nUhrzeit: 9:45 Uhr",
                "Event 2027-02-25 09:45",
            ),
            mail(
                "Appuntamento spostato",
                "Il suo appuntamento è stato spostato.\n" + table("Nuova data|25 febbraio 2027", "Ora|10:40"),
                "Event 2027-02-25 10:40",
            ),
        )

    @Test
    fun aLengthOrOpeningHoursGiveNoHour() =
        check(
            mail(
                "Rendez-vous déplacé",
                "Votre rendez-vous a été déplacé.\n" + table("Nouvelle date|25 février 2027", "Durée|1h30"),
                "Event 2027-02-25",
            ),
            mail(
                "Appointment moved",
                "Your appointment has moved.\n" + table("New appointment|25 February 2027", "Opening time|8:00am"),
                "Event 2027-02-25",
            ),
        )
}
