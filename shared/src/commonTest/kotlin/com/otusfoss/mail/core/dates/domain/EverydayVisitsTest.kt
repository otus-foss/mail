package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Appointments, tables, tickets and stays. */
class EverydayVisitsTest {
    @Test
    fun appointments() =
        check(
            mail(
                "Dental check-up",
                "This is to confirm your appointment on Monday 1 February at 09:40.",
                "Event 2027-02-01 09:40",
            ),
            mail(
                "Your appointment",
                "Date: 4 February 2027\nTime: 2.15pm\nWith: Dr Hollis",
                "Event 2027-02-04 14:15",
            ),
            mail(
                "Haircut booked",
                "You're booked in with Jo on 29 January at 17:30. See you then!",
                "Event 2027-01-29 17:30",
            ),
            mail(
                "Terminbestätigung",
                "Ihr Termin bei Dr. Weber ist am 3. Februar 2027 um 10:15 Uhr.",
                "Event 2027-02-03 10:15",
            ),
            mail(
                "Ihr Besichtigungstermin",
                "Termin: Freitag, 29.01.2027, 16:00 Uhr\nOrt: Seestrasse 4",
                "Event 2027-01-29 16:00",
            ),
            mail(
                "Rendez-vous confirmé",
                "Nous confirmons votre rendez-vous du 5 février à 11h00.",
                "Event 2027-02-05 11:00",
            ),
            mail(
                "Promemoria appuntamento",
                "Le ricordiamo l'appuntamento di giovedì 28 gennaio alle ore 15:00.",
                "Event 2027-01-28 15:00",
            ),
            mail(
                "Car service",
                "We've booked your service for 10 February at 8am. Please drop the keys at reception.",
                "Event 2027-02-10 08:00",
            ),
        )

    @Test
    fun tablesAndTickets() =
        check(
            mail(
                "Table confirmed",
                "Your table for 4 on Saturday 30 January at 19:30 is confirmed.",
                "Event 2027-01-30 19:30",
            ),
            mail(
                "Reservierung",
                "Ihre Reservation für 2 Personen am 6. Februar um 19 Uhr ist bestätigt.",
                "Event 2027-02-06 19:00",
            ),
            mail(
                "Your tickets",
                "The Lantern Players\nDate: 13 February 2027\nDoors: 19:00\nRow C, seats 4 and 5",
                "Event 2027-02-13 19:00",
            ),
            mail(
                "Votre réservation",
                "Réservation confirmée pour le 20 février à 20h.",
                "Event 2027-02-20 20:00",
            ),
            mail(
                "Prenotazione",
                "La tua prenotazione per il 27 febbraio alle 20:30 è confermata.",
                "Event 2027-02-27 20:30",
            ),
            mail(
                "Museum visit",
                "Booking reference QK3812\nVisit date: 7 February 2027\nEntry time: 11:00",
                "Event 2027-02-07 11:00",
            ),
        )

    @Test
    fun stays() =
        check(
            mail(
                "Your stay at Hotel Mara",
                "Check-in: 12 February 2027\nCheck-out: 14 February 2027",
                "Event 2027-02-12",
            ),
            mail(
                "Buchungsbestätigung",
                "Anreise: 19.02.2027\nAbreise: 21.02.2027\nDoppelzimmer mit Frühstück",
                "Event 2027-02-19",
            ),
            mail(
                "Confirmation de séjour",
                "Arrivée : 5 mars 2027\nDépart : 7 mars 2027",
                "Event 2027-03-05",
            ),
            mail(
                "La tua prenotazione",
                "Arrivo: 26/02/2027\nPartenza: 28/02/2027",
                "Event 2027-02-26",
            ),
        )
}
