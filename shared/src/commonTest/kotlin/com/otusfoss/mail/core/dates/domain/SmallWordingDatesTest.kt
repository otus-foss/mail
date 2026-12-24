package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val FOURTH = "Event 2027-02-04"

/** Trips on one day, tables with sums, and words that mean something else. */
class SmallWordingDatesTest {
    @Test
    fun aTripOnOneDayKeepsTheTimeItLeaves() =
        check(
            tuesday(
                "flight",
                "Departure: Fri, 19 Feb 2027, 06:55\nArrival: Fri, 19 Feb 2027, 08:10",
                "Event 2027-02-19 06:55",
                subject = "Your flight",
            ),
            tuesday(
                "treno",
                "Partenza: 19 febbraio 2027, 06:55\nArrivo: 19 febbraio 2027, 08:10",
                "Event 2027-02-19 06:55",
                subject = "Il tuo treno",
            ),
        )

    @Test
    fun aTableThatIsNoVisit() =
        check(
            tuesday("part of a word", "Date 04.02.2027\nTime 10:00", subject = "Determining our visitor numbers"),
            tuesday("a slip", "Date 04.02.2027\nTime 10:00\nTotal CHF 12.00", subject = "Your visit"),
            tuesday("an account", "Date 04.02.2027\nTime 10:00", subject = "Neue Buchung auf Ihrem Konto"),
            tuesday("a visit", "Date 04.02.2027\nTime 10:00", "$FOURTH 10:00", subject = "Your visit"),
        )

    @Test
    fun aCaseInCourtOrAColleagueLeaving() =
        check(
            tuesday("court", "The trial ends on 5 February 2027."),
            tuesday("app", "The trial ends on 5 February 2027 for your account.", "TrialEnd 2027-02-05"),
            tuesday("colleague", "Departure: 28 February 2027"),
            tuesday("stock", "Arrival: 5 March 2027"),
        )

    @Test
    fun somebodyElsesVisit() =
        check(
            tuesday("course", "Our next course is on 4 February 2027."),
            tuesday("full", "The class on 4 February 2027 is full."),
            tuesday("interview", "Our interview with Mara Stein on 4 February 2027."),
            tuesday("reduced", "Car service on 4 February 2027 is reduced."),
        )

    @Test
    fun otherMeaningsOfADueDate() =
        check(
            tuesday("pregnancy", "Your midwife wrote.\nYour due date: June 14, 2027"),
            tuesday("contest", "Einsendeschluss ist der 29. Januar 2027."),
            tuesday("trade pact", "The trade pact auto-renews on 1 March 2027 unless one side objects."),
            tuesday("yours", "Your plan auto-renews on 1 March 2027.", "Renewal 2027-03-01"),
        )
}
