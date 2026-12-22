package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val VISITED = "Event 2027-01-29"

/** A visit's sentence gives its date only when every word of it up to the date is known. */
class VisitSentenceDatesTest {
    @Test
    fun otherThingsThatMentionABooking() =
        check(
            DateCase("charge", "Your card will be charged for your reservation on 5 March 2027."),
            DateCase("balance", "The remaining balance for your booking will be taken on 5 March 2027."),
            DateCase("check-in opens", "Online check-in for your booking opens on 11 March 2027."),
            DateCase("a reminder", "A reminder of your appointment will be sent on 27 January 2027."),
            DateCase("about", "About your appointment, please note that on 28 January 2027 the car park is closed."),
            DateCase("expires", "Your reservation expires on 29 January 2027."),
            DateCase("released", "Your booking will be released on 29 January 2027."),
            DateCase("prices", "Prices for your booking may change on 5 March 2027."),
            DateCase("verfällt", "Ihre Reservierung verfällt am 22.01.2027."),
            DateCase("Restbetrag", "Der Restbetrag für Ihre Reservation wird am 05.03.2027 Ihrer Karte belastet."),
            DateCase("SMS", "Zu Ihrem Termin senden wir Ihnen am 27.01.2027 eine SMS."),
            DateCase("garage", "Vor Ihrem Termin: am 28.01.2027 ist die Tiefgarage gesperrt."),
            DateCase("sachez", "Pour votre rendez-vous, sachez que le 28 janvier 2027 le parking est fermé."),
            DateCase("en ligne", "Prenez votre rendez-vous en ligne dès le 25 janvier 2027."),
            DateCase("ti invieremo", "Per il tuo appuntamento ti invieremo un SMS il 27 gennaio 2027."),
        )

    @Test
    fun plainVisitSentences() =
        check(
            DateCase(
                "weekday first",
                "Your appointment is Thursday, January 28 at 10:20.",
                "Event 2027-01-28 10:20",
            ),
            DateCase("with a name", "You have an appointment with Dr Hill on 29 January.", VISITED),
            DateCase("dental", "Your dental appointment is on 29 January.", VISITED),
            DateCase("neuer Termin", "Ihr neuer Termin ist am 29.01.2027.", VISITED),
            DateCase("vom", "Gerne bestätigen wir Ihren Termin vom Donnerstag, 28. Januar.", "Event 2027-01-28"),
            DateCase("Sie haben", "Sie haben am 29.01.2027 einen Termin.", VISITED),
            DateCase(
                "date first",
                "Am 29.01.2027 um 10:00 Uhr haben Sie einen Termin bei uns.",
                "Event 2027-01-29 10:00",
            ),
            DateCase("on first", "On 29 January you have an appointment with Dr Hill.", VISITED),
            DateCase("vous avez", "Vous avez rendez-vous le 29 janvier 2027.", VISITED),
            DateCase("pour 4", "Votre réservation pour 4 personnes le 29 janvier 2027.", VISITED),
            DateCase("du", "Votre réservation du 29 janvier 2027.", VISITED),
            DateCase("sabato", "Il tuo appuntamento è sabato 30 gennaio 2027.", "Event 2027-01-30"),
            DateCase("ha un", "Ha un appuntamento il 29 gennaio 2027.", VISITED),
            DateCase("prenotazione", "La tua prenotazione del 29 gennaio 2027.", VISITED),
            DateCase("a greeting", "Dear Sam, we are pleased to confirm your booking for 29 January.", VISITED),
            DateCase(
                "a name and a time",
                "Reminder: your appointment with Dr. Anna Muster at 14:30 on 29 January.",
                "Event 2027-01-29 14:30",
            ),
        )

    @Test
    fun anUnknownWordGivesNothing() =
        check(
            DateCase("in the opening", "We have received your booking for 29 January."),
            DateCase("in the middle", "Your appointment letter was printed on 29 January."),
            DateCase("a capital after is", "Your appointment is Cancelled on 29 January."),
            DateCase("a colon", "Your appointment, to be clear: on 29 January we close."),
            DateCase("a comma", "Your appointment is confirmed, 29 January we are closed."),
            DateCase("booked then", "Sie haben am 29.01.2027 einen Termin gebucht."),
            DateCase("thanked today", "Thank you for your booking on 20 January 2027."),
            DateCase("a deadline word", "Liefertermin ist der 29.01.2027."),
            DateCase("too many", "Your appointment is at in on for with at in on for with 29 January."),
        )

    @Test
    fun theEarliestDayOfAStay() =
        check(
            DateCase("French", "Arrivée : 12 mars 2027\nDate de départ : 14 mars 2027", "Event 2027-03-12"),
            DateCase("English", "Arriving: 12 March 2027\nDeparture date: 14 March 2027", "Event 2027-03-12"),
            DateCase("Italian", "Arrivo: 12 marzo 2027\nData di partenza: 14 marzo 2027", "Event 2027-03-12"),
            DateCase("a hotel", "Arrival date: 12 March 2027\nDeparture date: 14 March 2027", "Event 2027-03-12"),
            DateCase("a flight", "Departure date: 12 March 2027\nArrival date: 13 March 2027", "Event 2027-03-12"),
            DateCase(
                "the time of the day that won",
                "Departure: 12 March 2027, 22:10\nArrival: 13 March 2027, 06:30",
                "Event 2027-03-12 22:10",
            ),
            DateCase("a return", "Return date: 14 March 2027"),
            DateCase("a parcel", "Arrival: 29 January 2027", subject = "Your parcel is on its way"),
        )

    @Test
    fun cellsOfATable() =
        check(
            DateCase("appointment", "Appointment Thursday 28 January 2027", "Event 2027-01-28"),
            DateCase("yours", "Your appointment Thursday 28 January 2027", "Event 2027-01-28"),
            DateCase("Termin", "Termin 29.01.2027 10:20 Uhr", "Event 2027-01-29 10:20"),
            DateCase("Ihr Termin", "Ihr Termin | 29.01.2027", VISITED),
            DateCase("rendez-vous", "Rendez-vous 29 janvier 2027 (cabinet 2)", VISITED),
            DateCase("appuntamento", "Appuntamento 29 gennaio 2027", VISITED),
            DateCase("check-in", "Check-in 29 January 2027", VISITED),
            DateCase("arrival", "Arrival 29 January 2027", VISITED),
            DateCase("Arrivée", "Arrivée 29 janvier 2027", VISITED),
            DateCase("more on the row", "Appointment 29 January 2027 was cancelled"),
        )

    @Test
    fun aDateRowWithATimeRow() {
        val rows = "Date Thursday 28 January 2027\nTime 10:20"
        val visit = "Event 2027-01-28 10:20"
        check(
            DateCase("English", rows, visit, "Your appointment"),
            DateCase("German", "Datum 28.01.2027\nUhrzeit 10:20 Uhr", visit, "Ihre Reservierung"),
            DateCase("French", "Date 28 janvier 2027\nHeure 10h20", visit, "Votre rendez-vous"),
            DateCase("Italian", "Data 28 gennaio 2027\nOra 10:20", visit, "La tua prenotazione"),
            DateCase("no visit in the subject", rows, "", "Your statement"),
            DateCase("an order", rows, "", "Your order booking"),
            DateCase("no time", "Date Thursday 28 January 2027", "", "Your appointment"),
        )
    }
}
