package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** A booking the words call off, while its data has no status or a confirmed one. */
class CancelledBookingTest {
    private val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })
    private val one = concert("2027-03-12T20:00:00+01:00", ""","reservationNumber":"A1"""")
    private val twoLegs =
        jsonLdMail(
            """[{"@type":"FlightReservation","reservationNumber":"Q1","reservationFor":
                {"flightNumber":"318","departureTime":"2027-03-12T07:10:00+01:00"}},
              {"@type":"FlightReservation","reservationNumber":"Q1","reservationFor":
                {"flightNumber":"319","departureTime":"2027-03-15T18:20:00+01:00"}}]""",
        )

    private fun read(
        subject: String = "Your booking",
        words: String = "Hello",
        html: String = one,
    ) = reader.read(dateMail(html = "<p>$words</p>$html", subject = subject))

    /** The number of dates given and of bookings called off. */
    private fun shown(
        subject: String = "Your booking",
        words: String = "Hello",
        html: String = one,
    ) = read(subject, words, html).let { "${it.dates.size} dates, ${it.calledOff.size} off" }

    @Test
    fun aCancellationInTheSubjectCallsTheBookingOff() {
        listOf(
            "Your flight has been cancelled",
            "Konzert abgesagt",
            "Buchung storniert",
            "Concert annulé",
            "Prenotazione annullata",
            "Cancelled: The Paper Lanterns",
            "Cancellation confirmation",
            "Stornierungsbestätigung für Ihre Buchung",
            "Stornobestätigung A1",
            "Confirmation d'annulation",
            "Conferma di cancellazione",
        ).forEach { assertEquals("0 dates, 1 off", shown(subject = it), it) }
        assertEquals(listOf("A1|the paper lanterns"), read("Konzert abgesagt").calledOff.map { it.booking })
        assertEquals(
            "2027-03-12",
            read("Konzert abgesagt")
                .calledOff
                .single()
                .day
                .toString(),
        )
    }

    @Test
    fun aCancellationInASentenceCallsTheBookingOff() {
        listOf(
            "Sorry, your booking was cancelled.",
            "Your ticket has been cancelled.",
            "Deine Reservierung wurde storniert.",
            "Wir haben Ihre Buchung storniert, die Veranstaltung ist abgesagt.",
            "Votre réservation a été annulée.",
            "La sua prenotazione è stata annullata.",
            "We have received your cancellation of this booking.",
        ).forEach { assertEquals("0 dates, 1 off", shown(words = it), it) }
    }

    @Test
    fun aMovedBookingIsNotSilenced() {
        listOf(
            "Your flight has been rescheduled.",
            "Konzert verschoben.",
            "Votre concert a été reporté.",
            "Il concerto è stato spostato.",
            "Your flight was cancelled. We have rebooked you on the next one.",
            "Your show was cancelled. Your new booking is below.",
        ).forEach { assertEquals("1 dates, 0 off", shown(words = it), it) }
    }

    @Test
    fun aHouseRuleOrAQuestionOfCancellingSilencesNothing() {
        listOf(
            "You can cancel until 11 March.",
            "Free cancellation until 11 March.",
            "Kostenlose Stornierung bis 11.03.",
            "If your flight is cancelled, we refund you.",
            "Cancelled bookings are not refunded after 24 hours.",
            "Your booking has not been cancelled.",
            "Deine Buchung wurde nicht storniert.",
            "Your newsletter subscription was cancelled.",
        ).forEach { assertEquals("1 dates, 0 off", shown(words = it), it) }
        listOf("Free cancellation for your booking", "Buchungsbestätigung mit kostenloser Stornierung").forEach {
            assertEquals("1 dates, 0 off", shown(subject = it), it)
        }
    }

    @Test
    fun onePartOfSeveralSilencesNothing() {
        listOf(
            "One of your tickets was cancelled.",
            "The ticket of one passenger was cancelled.",
            "Seat 4A was cancelled from your booking.",
            "Einer deiner Plätze wurde storniert, die Buchung bleibt.",
        ).forEach { assertEquals("1 dates, 0 off", shown(words = it), it) }
        assertEquals("1 dates, 0 off", shown("Booking cancelled", "One of your tickets was cancelled."))
    }

    @Test
    fun oneLegOfTwoSilencesNothingAndTheWholeTripBoth() {
        assertEquals("2 dates, 0 off", shown("Your flight has been cancelled", html = twoLegs))
        assertEquals("2 dates, 0 off", shown(words = "Your return flight was cancelled.", html = twoLegs))
        assertEquals("0 dates, 2 off", shown(words = "Your booking was cancelled.", html = twoLegs))
        assertEquals("0 dates, 2 off", shown(words = "Your flights have been cancelled.", html = twoLegs))
    }

    @Test
    fun theWordsGiveNoEventEitherForACancelledVisit() {
        listOf("Your flight has been cancelled", "Konzert abgesagt", "Stornierungsbestätigung").forEach {
            val mail = dateMail(plain = "Your appointment on 12 March 2027 at 20:00 is confirmed.", subject = it)
            assertEquals(emptyList(), reader.read(mail).dates, it)
        }
        val sorry = "Your appointment on 12 March 2027 at 20:00.\nSorry, your booking was cancelled."
        assertEquals(emptyList(), reader.read(dateMail(plain = sorry)).dates)
    }

    @Test
    fun smallPrintLeavesAConfirmedBooking() {
        listOf(
            "You're protected when your trip is cancelled or delayed.",
            "Tickets are refunded only when the event is cancelled.",
            "No refunds except where a show is cancelled by the promoter.",
            "A booking that is cancelled after 30 March is charged in full.",
            "Toute réservation est annulée sans paiement sous 24 heures.",
        ).forEach { assertEquals("1 dates, 0 off", shown(words = it), it) }
    }

    @Test
    fun aShowThatDoesNotTakePlaceTakesItsBooking() {
        listOf(
            "We're sorry: the show on 12 March 2027 won't take place.",
            "Das Konzert vom 12. März 2027 findet nicht statt.",
            "Unfortunately the show won't take place.",
        ).forEach { assertEquals("0 dates, 1 off", shown(words = it), it) }
    }

    @Test
    fun aCancellationThatNamesADayTakesThatDay() {
        val outbound = "Your flight from Zurich on 12 March 2027 was cancelled."

        val found = read(words = outbound, html = twoLegs)

        assertEquals(listOf("2027-03-15"), found.dates.map { it.day.toString() })
        assertEquals(listOf("Q1|318"), found.calledOff.map { it.booking })
    }

    @Test
    fun whereTheDataMarksACancellationTheWordsAddNothing() {
        val hotelOff =
            jsonLdMail(
                """[{"@type":"LodgingReservation","reservationNumber":"H9","reservationStatus":
                    "ReservationCancelled","checkinDate":"2027-04-02","reservationFor":{"name":"Meridian Bay"}},
                  {"@type":"EventReservation","reservationNumber":"55","reservationFor":
                    {"name":"Night Ferry","startDate":"2027-05-08T20:00:00+02:00"}}]""",
            )

        assertEquals("1 dates, 1 off", shown("Hotel booking cancelled", "Your hotel booking is off.", hotelOff))
    }

    @Test
    fun aShowCalledOffAfterMidnightIsOnTheDayItsClockNames() {
        val late =
            concert(
                "2027-03-12T23:30:00Z",
                ""","reservationNumber":"A1","reservationStatus":"https://schema.org/ReservationCancelled"""",
            )

        val off = read(words = "13 March 2027 00:30", html = late).calledOff.single()

        assertEquals("2027-03-13", off.day.toString())
    }

    @Test
    fun aReplacementStillToComeOrAPassengerAsTheReasonLeavesItCancelled() {
        listOf(
            "Your booking has been cancelled. A replacement date will be announced soon.",
            "Your booking has been cancelled. Please contact us for a replacement ticket.",
            "Das Konzert wurde abgesagt. Ein Ersatztermin wird noch bekannt gegeben.",
            "Your entire booking has been cancelled because a passenger is ill.",
        ).forEach { assertEquals("0 dates, 1 off", shown(words = it), it) }
        assertEquals("1 dates, 0 off", shown(words = "Your flight was cancelled. We booked you a replacement flight."))
    }
}
