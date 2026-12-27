package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A stay from a day to a day beside a word of booking starts on the first. */
class StayedDaysTest {
    private val start = "Event 2027-07-03"

    @Test
    fun aConfirmedStayStartsOnItsFirstDayInEveryLanguage() =
        check(
            mail("Booking confirmed", "We confirm your booking from 3 July 2027 to 10 July 2027.", start),
            mail("Buchungsbestätigung", "Wir bestätigen Ihre Buchung vom 3. bis 10. Juli.", start),
            mail("Votre réservation", "Je vous confirme la chambre bleue du 3 au 10 juillet.", start),
            mail("Conferma prenotazione", "Confermiamo la vostra camera dal 3 al 10 luglio 2027.", start),
            mail("Your booking is confirmed", table("Your stay|3 July 2027 - 10 July 2027"), start),
        )

    @Test
    fun aSentenceThatConfirmsTheReadersStayNeedsNoOtherWord() =
        check(
            mail("The lodge", "Your stay from 3 to 10 July 2027 is confirmed.", start),
            mail("Berghaus", "Ihr Aufenthalt vom 3.–10. Juli 2027 ist bestätigt.", start),
            mail("Le gîte", "Votre chambre est réservée du 3 au 10 juillet 2027.", start),
            mail("La pensione", "Confermiamo il Suo soggiorno dal 3 al 10 luglio 2027.", start),
        )

    @Test
    fun aStayStillToBeConfirmedGivesNothing() =
        check(
            mail("Le gîte", "Pour confirmer votre séjour du 3 au 10 juillet 2027, versez un acompte."),
            mail("La pensione", "Se conferma il Suo soggiorno dal 3 al 10 luglio 2027, prepariamo la camera."),
            mail("Berghaus", "Können Sie Ihren Aufenthalt vom 3. bis 10. Juli 2027 bitte bestätigen?"),
        )

    @Test
    fun theLastDayOfAStretchIsNoDateOfItsOwn() =
        check(
            mail("Votre réservation", "Votre réservation du 3 au 10 juillet 2027 est confirmée.", start),
            mail("Zahlungspause", "Vom 3. bis 10. Juli 2027 zahlen Sie keine Parkgebühr."),
            mail("Back office", "From 3 to 10 July 2027 please pay at the back office."),
            mail("Rechnung", "Bitte zahlen Sie die Rechnung 12 bis 10. Juli 2027.", "Due 2027-07-10"),
        )

    @Test
    fun aPeriodThatIsNoStayGivesNothing() =
        check(
            mail("Your booking", "Your booking can be changed free of charge from 3 July 2027 to 10 July 2027."),
            mail("Ihre Buchung", "Ihre Buchung ist vom 1. März bis 30. April kostenlos stornierbar."),
            mail("Betriebsferien", "Unser Büro ist vom 3. bis 10. Juli geschlossen. Ihre Buchung ist bestätigt."),
            mail("Sommeraktion", "Buchen Sie ein Zimmer vom 3. bis 10. Juli 2027."),
            mail("Votre assurance", "Votre réservation est couverte du 3 juillet 2027 au 2 juillet 2028."),
            mail("Cancellation", "Your booking from 3 to 10 July has been cancelled."),
            mail("Your booking", "Your room will be renovated from 3 to 10 July 2027."),
            mail("Votre réservation", "Votre chambre sera en travaux du 3 au 10 juillet."),
            mail("Your booking", "Our booking desk is away from 3 to 10 July 2027."),
        )

    @Test
    fun aStayTheReaderIsAskedToConfirmGivesNothing() =
        check(
            mail("Your booking", "Please confirm your stay from 12 to 15 March 2027."),
            mail("Your booking", "If you confirm your stay from 12 to 15 March 2027, we will prepare the room."),
            mail("Ihre Buchung", "Bitte bestätigen Sie Ihren Aufenthalt vom 3. bis 10. Juli 2027."),
        )

    @Test
    fun aCheckOutThatRepeatsAStaysEndStartsOnItsFirstDay() =
        check(
            mail(
                "Your booking",
                "Your room from 3 to 10 March 2027 is confirmed.\nCheck-out: 10 March 2027 at 11:00",
                "Event 2027-03-03",
            ),
        )
}
