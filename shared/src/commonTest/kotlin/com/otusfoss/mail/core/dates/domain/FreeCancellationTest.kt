package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A day until which the reader may cancel for free is no day to pay or to keep. */
class FreeCancellationTest {
    @Test
    fun aFreeCancellationDayIsNoDeadline() =
        check(
            mail("Buchungsbestätigung", table("Kostenlos stornierbar bis|20.05.2027")),
            mail("Reservierung", table("Kostenfrei annullierbar bis|20.05.2027")),
            mail("Booking", table("Cancel for free until|20 May 2027")),
            mail("Réservation", table("Annulation sans frais jusqu'au|20 mai 2027")),
            mail("Prenotazione", table("Cancellazione gratuita entro|20 maggio 2027")),
        )

    @Test
    fun aFeeForCancellingIsStillADeadline() =
        check(
            mail("Rechnung", table("Stornokosten zahlbar bis|20.05.2027"), "Due 2027-05-20"),
            mail("Anmeldung", table("Anmeldung bis|20.05.2027"), "Due 2027-05-20"),
        )
}
