package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DAY = "Event 2027-01-29"
private const val AT_TEN = "$DAY 10:00"

/** Visits read by their parts: who meets whom or who comes, and a day with an hour. */
class VisitsByPartsDatesTest {
    @Test
    fun senderAndReaderTogetherAreAVisitAndOthersAreNone() =
        check(
            tuesday("treffen", "Dann treffen wir uns am Freitag, 29. Januar um 10:00 Uhr beim Bahnhof.", AT_TEN),
            tuesday("retrouve", "Alors on se retrouve le vendredi 29 janvier à 10h00 devant la porte.", AT_TEN),
            tuesday("vediamo", "Allora ci vediamo venerdì 29 gennaio alle 10:00.", AT_TEN),
            tuesday("Marta", "Io e Marta ci vediamo venerdì 29 gennaio alle 10:00."),
            tuesday("mon frère", "Mon frère et moi, on se retrouve le vendredi 29 janvier à 10h00."),
            tuesday("bank", "Wir treffen uns am Freitag, 29. Januar um 10:00 Uhr mit der Bank."),
            tuesday("exam", "Tom's exam is on Friday 29 January at 10:00."),
            tuesday("Paul", "Paul ist am Freitag, 29. Januar um 10:00 Uhr beim Arzt eingetragen."),
        )

    @Test
    fun theSenderComesToTheReaderOrDoesWhatWasAgreed() =
        check(
            tuesday("measure", "I'll come on Friday 29 January at 10:00 to measure the kitchen.", AT_TEN),
            tuesday("London", "I'll come to London on Friday 29 January at 10:00."),
            tuesday("facciamo", "Facciamo venerdì 29 gennaio alle 10:00, come d'accordo.", AT_TEN),
            tuesday("montieren", "Wir montieren Ihre Küche am Freitag, den 29. Januar.", DAY),
        )

    @Test
    fun aBookingStatedAgainGivesItsNewDay() =
        check(
            tuesday("new time", "We've had to move your visit. Your new time is Friday 29 January at 10:00.", AT_TEN),
            tuesday("replaced", "Your appointment on 22 January is replaced by Friday 29 January at 10:00.", AT_TEN),
        )

    @Test
    fun enteredForACheckUpIsAVisit() =
        check(
            tuesday(
                "Mag.",
                "Ich habe Sie am 29. Januar um 10:00 Uhr zur Kontrolle bei Mag. Huber eingetragen.",
                AT_TEN,
            ),
            tuesday("halb", "Die Nachkontrolle machen wir am Freitag, 29. Januar, um halb fünf.", DAY),
            tuesday("erinnere", "Ich erinnere Sie an Ihren Termin am Freitag, 29. Januar.", DAY),
        )
}
