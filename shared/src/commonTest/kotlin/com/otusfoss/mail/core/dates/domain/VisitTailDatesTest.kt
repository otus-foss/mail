package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val NINTH = "Event 2027-02-09"

/** What stands after a visit's date decides as much as what stands before it. */
class VisitTailDatesTest {
    @Test
    fun aVisitThatIsOff() =
        check(
            tuesday("go ahead", "Your appointment on 9 February 2027 at 08:15 can't go ahead."),
            tuesday("take place", "Your appointment on 9 February 2027 won't take place."),
            tuesday("changed", "Your appointment on 9 February 2027 has been changed."),
            tuesday("stattfinden", "Ihr Termin am 21. Januar 2027 um 10:40 Uhr kann leider nicht stattfinden."),
            tuesday("gestrichen", "Ihr Flug am 21. Januar 2027 ist gestrichen."),
            tuesday("avoir lieu", "Votre rendez-vous du 21 janvier 2027 ne pourra pas avoir lieu."),
            tuesday("supprimé", "Votre vol du 21 janvier 2027 est supprimé."),
            tuesday("ritardo", "Il tuo volo del 21 gennaio 2027 è in ritardo."),
            tuesday("waiting list", "Your reservation for 12 February 2027 is on our waiting list."),
            tuesday("pending", "Your reservation for 12 February 2027 is pending."),
            tuesday("declined", "Your booking for 12 February 2027 was declined."),
            tuesday("that", "We confirm that your appointment on 9 February 2027 is cancelled."),
            tuesday("after a complete one", "Your appointment is on 9 February 2027 but is now full."),
        )

    @Test
    fun aStatementCompleteBeforeItsDate() =
        check(
            tuesday("is on", "Your appointment is on 9 February 2027, please bring your card.", NINTH),
            tuesday("confirms", "We confirm your appointment on 9 February 2027.", NINTH),
            tuesday("has it", "You have an appointment on 9 February 2027, we look forward to it.", NINTH),
            tuesday("and", "Your appointment is on 9 February 2027 and the car park is closed.", NINTH),
        )

    @Test
    fun aHarmlessRest() =
        check(
            tuesday("is confirmed", "Your appointment on 9 February 2027 at 08:15 is confirmed.", "$NINTH 08:15"),
            tuesday("a room", "Your appointment on 9 February 2027 at 08:15 in room 4.", "$NINTH 08:15"),
            tuesday("gebucht", "Ihr Termin am 9. Februar 2027 um 10:40 Uhr wurde gebucht.", "$NINTH 10:40"),
            tuesday("confirmé", "Votre rendez-vous du 9 février 2027 est confirmé.", NINTH),
            tuesday("confermato", "Il tuo appuntamento del 9 febbraio 2027 è confermato.", NINTH),
        )

    @Test
    fun whatSaysThatNothingChanged() =
        check(
            tuesday("not moved", "Your appointment on 9 February hasn't been moved.", NINTH),
            tuesday("annulé", "Votre rendez-vous du 9 février n'a pas été annulé.", NINTH),
            tuesday("findet statt", "Die Führung am 9. Februar findet statt.", NINTH),
            tuesday("findet nicht statt", "Die Führung am 9. Februar findet nicht statt."),
            tuesday("ours", "Unser Kurs am 9. Februar findet statt."),
        )

    @Test
    fun theDayABookingWasMade() =
        check(
            tuesday("eingegangen", "Ihre Buchung vom 12. Januar 2027 ist bei uns eingegangen."),
            tuesday("received", "Your booking of 12 January 2027 has been received."),
            tuesday("reçue", "Votre réservation du 12 janvier 2027 a bien été reçue."),
            tuesday("a time to come", "Your appointment is on 12 January 2027 at 18:00.", "Event 2027-01-12 18:00"),
        )
}
