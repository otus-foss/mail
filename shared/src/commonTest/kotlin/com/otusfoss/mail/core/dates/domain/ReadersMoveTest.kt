package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** The new day of a move that no word for a visit names. */
class ReadersMoveTest {
    @Test
    fun theReadersMoveToATimeIsReadAndTheSendersOwnIsNot() =
        check(
            mail("Your check", "We've moved your check to Thursday 17 June, same time, 9.30am.", "Event 2027-06-17"),
            mail("Pepe", "Spostiamo Pepe a giovedì 13 maggio, sempre alle 16:30.", "Event 2027-05-13"),
            mail("News", "We've moved our newsletter to Thursday 17 June, same time as always."),
        )

    @Test
    fun whatTheSenderMustMoveIsReadBehindTheDay() =
        check(
            mail(
                "Ihr Termin",
                "Wir müssen Ihren Termin deshalb auf Donnerstag, 18. März, 14.15 Uhr verschieben.",
                "Event 2027-03-18 14:15",
            ),
        )
}
