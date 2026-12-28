package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A mail that says something is settled for the reader gives its one day with a time. */
class SettledDatesTest {
    @Test
    fun aStayFromDayToDayAfterItWasEnteredStartsOnTheFirst() =
        check(
            mail(
                "Berghaus",
                "Ich habe euch eingetragen:\nFreitag, 19. Februar bis Sonntag, 21. Februar 2027",
                "Event 2027-02-19",
            ),
            mail(
                "The lodge",
                "I have put you down:\nFriday 19 February to Sunday 21 February 2027",
                "Event 2027-02-19",
            ),
            mail("The lodge", "We are open:\nFriday 19 February to Sunday 21 February 2027"),
        )

    @Test
    fun aNumberedSeatIsTheReaders() =
        check(
            mail("Deine Kinotickets", "Sa, 13.02.2027, 20:15 Uhr\nReihe 7, Platz 9", "Event 2027-02-13 20:15"),
            mail("Order 51", "Thursday 4 November 2027, 7.30 pm\nRow 9, seats 14 and 15", "Event 2027-11-04 19:30"),
        )

    @Test
    fun aListThatTheReaderIsOffOrThatOnlyIsLongSilencesNothing() =
        check(
            mail(
                "See you",
                "Your booking: Sunday 14 February 2027, 8pm\nWe have a long waiting list, so ring us.",
                "Event 2027-02-14 20:00",
            ),
            mail(
                "Good news",
                "The place is yours. You are no longer on the waiting list.\n18 February 2027, 9 am",
                "Event 2027-02-18 09:00",
            ),
            mail("Your booking", "You are on the waiting list for Sunday 14 February 2027, 8pm."),
        )

    @Test
    fun anAppointmentCardSaysThatItIsBooked() =
        check(
            mail(
                "Biscuit's appointment card",
                "Monday 14 June 2027 at 3.20 pm\nWith our nurse",
                "Event 2027-06-14 15:20",
            ),
            mail("Terminkarte", "Montag, 14. Juni 2027, 15.20 Uhr\nBei unserer Praxis", "Event 2027-06-14 15:20"),
        )

    @Test
    fun aWhatIfWithNoIfCallsNothingOff() =
        check(
            mail(
                "Ihre Fahrkarte",
                "Hinfahrt am Freitag, 29.01.2027\nab 07:28 Aadorf\nFällt Ihr Zug aus, ist die Zugbindung aufgehoben.",
                "Event 2027-01-29 07:28",
            ),
        )

    @Test
    fun theMailSaysWhatItsDayIsFor() =
        check(
            mail(
                "You're booked",
                "Your place is confirmed, Rosa.\nWe kick things off on Tuesday 26 January 2027 at 18:00.",
                "Event 2027-01-26 18:00",
            ),
            mail(
                "Come along",
                "Please come to our housewarming!\nBalloons go up: Saturday 30 January 2027, 4 o'clock in the afternoon",
                "Event 2027-01-30 16:00",
            ),
            mail(
                "Anmeldung bestätigt",
                "Schön, dass du dabei bist.\nErster Abend: Dienstag, 26. Januar 2027, 19:00 Uhr",
                "Event 2027-01-26 19:00",
            ),
            mail(
                "Ich werde 70",
                "Ich will das mit euch feiern. Die Sause beginnt am 30. Januar 2027 ab 15 Uhr im Schrebergarten.",
                "Event 2027-01-30 15:00",
            ),
            mail(
                "Les 20 ans de la chorale",
                "Nous serions ravis de vous compter parmi nous.\nÇa démarre le samedi 30 janvier 2027 à 17h.",
                "Event 2027-01-30 17:00",
            ),
            mail(
                "Iscrizione confermata",
                "La tua iscrizione è andata a buon fine.\nPrima serata: martedì 26 gennaio 2027, ore 20:30",
                "Event 2027-01-26 20:30",
            ),
        )

    @Test
    fun theTimeMayStandOnALineOfItsOwn() =
        check(
            mail("Your tickets", "Date: 26 January 2027\nStart: 19:45\nSeats: row C", "Event 2027-01-26 19:45"),
            mail("Ihre Plätze", "Datum 26. Januar 2027\nAnpfiff 14.00 Uhr", "Event 2027-01-26 14:00"),
            mail("Votre billet", "Date 26 janvier 2027\nDépart 17h46, Vaubrisson", "Event 2027-01-26 17:46"),
            mail("I tuoi biglietti", "Data 26 gennaio 2027\nInizio 21:00", "Event 2027-01-26 21:00"),
        )

    @Test
    fun aShowOrderedWithItsTicketsIsSettled() =
        check(
            mail(
                "Order 5518 confirmed",
                "The Brass Otters\nSaturday 27 March 2027, 19:30\n2 x standing\nYour e-tickets are attached.",
                "Event 2027-03-27 19:30",
            ),
            mail(
                "Bestellung 5518 bestätigt",
                "Die Messingotter\nSamstag, 27. März 2027, 19:30 Uhr\n2 x Stehplatz\nDeine Tickets sind im Anhang.",
                "Event 2027-03-27 19:30",
            ),
            mail(
                "Commande 5518 confirmée",
                "Les Loutres\nsamedi 27 mars 2027 à 19h30\n2 x debout\nVos billets sont joints.",
                "Event 2027-03-27 19:30",
            ),
            mail(
                "Order complete - The Brass Otters",
                "You're going!\nYour tickets are in the app.\nTHE BRASS OTTERS\nFriday 26 March 2027\n" +
                    "Doors 6.30 pm, show 7.30 pm\nThe Leeds date on 28 March has been cancelled.",
                "Event 2027-03-26 19:30",
            ),
            mail(
                "You're booked in",
                "Hi Max, you're booked in!\nTrim with Leila\nSaturday 30 January 2027\n11:00 - 11:45",
                "Event 2027-01-30 11:00 45m",
            ),
        )

    @Test
    fun aSenderWhoWroteTheReaderDownConfirms() =
        check(
            mail("Hello", "You're now booked in for Thursday 4 February 2027 at 9.30am.", "Event 2027-02-04 09:30"),
            mail(
                "Guten Tag",
                "Ich habe Sie neu am Donnerstag, 4. Februar 2027 um 9.30 Uhr eingetragen.",
                "Event 2027-02-04 09:30",
            ),
            mail("Bonjour", "Je vous ai mis au jeudi 4 février 2027 à 9h30.", "Event 2027-02-04 09:30"),
        )

    @Test
    fun somethingElseStaysSomethingElse() =
        check(
            mail("Booking confirmed", "Your booking is in. The pool reopens on 6 February 2027 at 07:00."),
            mail(
                "Table confirmed",
                "Your table is set. Please note our quiz next door is on 28 January 2027 at 20:00.",
            ),
            mail("Order confirmed", "Your order is confirmed. Collect it on 22 January 2027 at 14:00."),
            mail("You're registered", "You're registered for our weekly news. Next issue: 18 January 2027 at 09:00."),
            mail("Your reservation request", "We received your request for 22 January 2027 at 19:30 and will check."),
            mail("Anmeldung bestätigt", "Die Unterlagen werden am 18. Januar 2027 um 12:00 Uhr freigeschaltet."),
            mail("Inscription confirmée", "La billetterie ouvrira le 3 février 2027 à 10h."),
            mail("Iscrizione confermata", "Il sondaggio si chiude il 3 febbraio 2027 alle 18:00."),
            mail("Your tickets", "Your seat from CHF 49. Flights on 5 March 2027 at 07:00."),
            mail("Booking confirmed", "Your place is confirmed: 26 January 2027 at 18:00.", "", fromList = true),
        )

    @Test
    fun aMessageThatSomebodyGotBooksNothing() =
        check(
            mail("Hello", "You've got a message.\nThe price changes on 12 March 2027 at 09:00."),
            mail("Hello", "You've got a table.\nDinner starts on 12 March 2027 at 19:00.", "Event 2027-03-12 19:00"),
        )
}
