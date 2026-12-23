package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val AT_TEN = "Event 2027-01-22 10:00"

/** Visits stated in plain sentences: who comes, who is asked over, and whose "the lesson" is. */
class StatedVisitsDatesTest {
    @Test
    fun somebodyOfTheSendersComesToTheReader() =
        check(
            tuesday(
                "english",
                "Our caretaker Ms Okafor will check the meters in your flat on 22 January at 10am.",
                AT_TEN,
            ),
            tuesday("german comes", "Unser Lehrling Nino kommt am 22. Januar um 10 Uhr zu Ihnen.", AT_TEN),
            tuesday("french", "Notre collègue Aline repassera chez vous le 22 janvier à 10h.", AT_TEN),
            tuesday("italian", "Il nostro apprendista Lorenzo passerà da lei il 22 gennaio alle 10:00.", AT_TEN),
            tuesday("job", "Vengo io a montarla venerdì 22 gennaio alle 10:00.", AT_TEN),
            tuesday("elsewhere", "Our caretaker will talk to the board on 22 January at 10am."),
            tuesday("watching", "Vengo a vedere il concerto venerdì 22 gennaio alle 10."),
        )

    @Test
    fun anAnswerMayAskTheReaderOver() =
        check(
            tuesday("komm", "Danke für deine Bewerbung. Komm am 22. Januar um 10 Uhr in die Werkstatt.", AT_TEN),
            tuesday("venir", "Merci pour votre candidature. Je vous propose de venir le 22 janvier à 10h.", AT_TEN),
            tuesday(
                "show",
                "I can show you round on Friday 22 January at 10am, so please don't be early. See you there",
                AT_TEN,
            ),
            tuesday("anyone", "Thanks for your message. Come in on any day, each Friday, from 22 January at 10am."),
            tuesday("unasked", "Komm am 22. Januar um 10 Uhr in die Werkstatt."),
        )

    @Test
    fun theSenderMayShowTheReaderOverOrSayToCome() =
        check(
            tuesday(
                "zeigen",
                "Danke für Ihre Nachricht. Ich kann Ihnen den Raum am 22. Januar um 10 Uhr zeigen.",
                AT_TEN,
            ),
            tuesday("venga", "Grazie per il suo messaggio. Venga venerdì 22 gennaio alle 10:00.", AT_TEN),
            tuesday("fit", "I'll come and fit it on Friday 22 January at 10am.", AT_TEN),
        )

    @Test
    fun aChoiceOrAnOrderStillToMakeIsNoVisit() =
        check(
            tuesday("choice", "Merci pour votre message. Venez le jeudi 21 à 18h ou le vendredi 22 janvier à 10h."),
            tuesday("back", "Merci pour votre message. Je vous propose de venir le 22 janvier à 10h, ça vous va ?"),
            tuesday("order", "Book in now and our fitter will come to you on Friday 22 January at 10am."),
        )

    @Test
    fun theVisitIsTheReadersWhenTheyBookedOrApplied() =
        check(
            tuesday(
                "applied",
                "Thank you for your application. The interview will take place on 22 January at 10am.",
                AT_TEN,
            ),
            tuesday("booked", "Thanks for booking the block. First lesson is this Friday, 22 January at 10am.", AT_TEN),
            tuesday(
                "german",
                "Danke für deine Anmeldung. Die erste Probe findet am 22. Januar um 10 Uhr statt.",
                AT_TEN,
            ),
            tuesday("lesson", "Danke für deine Anmeldung. Die erste Lektion ist am 22. Januar um 10 Uhr.", AT_TEN),
            tuesday("nobody's", "The interview will take place on 22 January at 10am."),
        )

    @Test
    fun whetherTheDayDoesNotSuitIsSmallPrint() =
        check(
            tuesday(
                "nicht",
                "Unser Monteur kommt am 22. Januar um 10 Uhr bei Ihnen vorbei.\n\nPasst Ihnen der Tag nicht? Ruf an.",
                AT_TEN,
            ),
            tuesday("asked", "Unser Monteur kommt am 22. Januar um 10 Uhr bei Ihnen vorbei.\n\nPasst Ihnen der Tag?"),
        )

    @Test
    fun aNewPartThatSomebodyBringsSellsNothing() =
        check(
            tuesday("pane", "Unser Kollege kommt am 22. Januar um 10 Uhr zu Ihnen und setzt die neue Tür ein.", AT_TEN),
        )

    @Test
    fun aWeddingAsksItsGuestsAndSaysTheHourInWords() =
        check(
            mail(
                "Ida & Malik are getting married",
                "We would love you to join us for our wedding\n\non Friday 22 January 2027\nat ten o'clock (10:00)",
                AT_TEN,
            ),
        )

    @Test
    fun aSentenceMayGoRoundItsDate() =
        check(
            tuesday("split", "Unser Monteur kommt\n\nam 22. Januar um 10 Uhr\n\nbei Ihnen vorbei.", AT_TEN),
        )
}
