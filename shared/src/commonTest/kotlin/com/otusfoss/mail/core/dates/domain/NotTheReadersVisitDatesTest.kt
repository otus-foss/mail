package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val AT_TEN = "Event 2027-01-22 10:00"

/** Visits that are somebody else's, over, or only shown as an example. */
class NotTheReadersVisitDatesTest {
    @Test
    fun whatAThirdPersonHasOrWasGivenIsNotTheReaders() =
        check(
            tuesday("she", "Sie hat den Termin für die Brille bekommen: Freitag, 22. Januar um 7 Uhr."),
            tuesday("got it", "Lorenz ha ottenuto un colloquio, confermato per venerdì 22 gennaio alle 14.30."),
            tuesday("given", "Mira has been offered an interview on Friday 22 January at 10am, you know."),
            tuesday(
                "polite you",
                "Sie haben einen Termin am Freitag, 22. Januar um 10 Uhr bekommen.",
                "Event 2027-01-22 10:00",
            ),
        )

    @Test
    fun aRelativesOrANamedPersonsVisitIsNotTheReaders() =
        check(
            tuesday("mamie", "Mamie a obtenu un rendez-vous confirmé le vendredi 22 janvier à 8h."),
            tuesday("julie", "Merci pour votre inscription. Le premier cours de Julie est le 22 janvier à 16h."),
            tuesday(
                "lena",
                "Danke für deine Anmeldung. Lena hat die erste Stunde am 22. Januar um 16 Uhr bekommen.",
            ),
            tuesday(
                "yoga",
                "Merci pour votre inscription. Le premier cours de yoga est le 22 janvier à 16h.",
                "Event 2027-01-22 16:00",
            ),
        )

    @Test
    fun aVisitOfTheReadersKinIsNotTheReaders() =
        check(
            tuesday("brother", "Your brother's appointment is confirmed for Friday 22 January at 10am."),
            tuesday("Schwester", "Der Termin Ihrer Schwester ist am Freitag, 22. Januar um 10 Uhr."),
            tuesday("frère", "Le rendez-vous de votre frère est confirmé le vendredi 22 janvier à 10h."),
            tuesday("sorella", "L'appuntamento di sua sorella è confermato per venerdì 22 gennaio alle 10."),
        )

    @Test
    fun aVisitWithTheReadersKinIsTheReaders() =
        check(
            tuesday("with", "Your appointment with your sister is confirmed for 22 January at 10 am.", AT_TEN),
            tuesday("und", "Wir bestätigen den Termin für Sie und Ihre Schwester am 22. Januar um 10 Uhr.", AT_TEN),
            tuesday("avec", "Nous confirmons votre rendez-vous avec votre soeur le 22 janvier à 10h.", AT_TEN),
            tuesday("and", "The massage for you and your sister is booked for 22 January at 10 am.", AT_TEN),
            tuesday("mother", "Your appointment with your mother is confirmed for 22 January at 10 am.", AT_TEN),
            tuesday("e", "Il massaggio per lei e sua sorella è prenotato per il 22 gennaio alle 10.", AT_TEN),
        )

    @Test
    fun aPasswordThatWasChangedIsNoVisit() =
        check(
            tuesday(
                "mot de passe",
                "Le mot de passe de votre compte Allotel a été modifié le 22 janvier 2027 à 09:41.",
            ),
        )

    @Test
    fun aFinishedVisitIsNoneButABookingThatIsCompleteStands() =
        check(
            tuesday("done", "Ihr Servicetermin am Freitag, 22. Januar um 7:30 Uhr ist abgeschlossen."),
            tuesday("fatto", "Il suo intervento di venerdì 22 gennaio alle 8 è concluso."),
            tuesday(
                "made",
                "Your booking is complete: your appointment on Friday 22 January at 10am.",
                "Event 2027-01-22 10:00",
            ),
        )

    @Test
    fun anExampleIsNoDate() =
        check(
            tuesday("esempio", "Riceve un SMS, per esempio: \"Appuntamento confermato: ven 22 gennaio ore 7:40\"."),
            tuesday("example", "We text you, for example: your appointment is booked for 22 January at 10am."),
        )

    @Test
    fun theSendersOwnVisitIsNotTheReaders() {
        val text = "My appointment has been moved to 19 March 2027 at 10:00."
        check(mail("Update", text))
        visitStays(text)
        visitTakenBack("I am ill, so my class on 12 March 2027 is cancelled.")
    }

    @Test
    fun theVousOfARendezVousIsNoAddress() =
        check(
            tuesday("mine", "J'ai rendez-vous chez le dentiste le lundi 18 janvier 2027 à 10h00."),
            tuesday(
                "yours",
                "Votre rendez-vous est confirmé le lundi 18 janvier 2027 à 10h00.",
                "Event 2027-01-18 10:00",
            ),
        )

    @Test
    fun aParentsEveningIsNoRelativesVisit() =
        check(
            tuesday(
                "parents' evening",
                "Your parents' evening appointment is on Thursday 11 February 2027 at 6pm with Mr Okafor.",
                "Event 2027-02-11 18:00",
            ),
        )

    @Test
    fun anEnglishDoOrSoIsNoGermanWeekday() =
        check(
            tuesday("do", "We'll do 22 January at 10:00 for your fitting.", "Event 2027-01-22 10:00"),
            tuesday("so", "So 22 January at 10:00 is confirmed for your appointment.", "Event 2027-01-22 10:00"),
            tuesday("Do.", "Ihr Termin ist am Do, 22. Januar 2027 um 10 Uhr bestätigt."),
        )

    @Test
    fun whatSomeoneElseIsToldToPayIsNotTheReaders() =
        check(mail("Hello", "Please tell Anna that she has to pay by 15 February 2027."))
}
