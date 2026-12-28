package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A course's numbered dates and a tour's numbered days start on the first still to come. */
class SeriesDatesTest {
    private val lessons = table("No|Date|Time", "1|25.05.2027|17:45", "2|01.06.2027|17:45")

    @Test
    fun aConfirmedCourseStartsOnItsFirstNumberedDate() =
        check(
            mail("Kursbestätigung Schwimmen", lessons, "Event 2027-05-25 17:45"),
            mail("Booking confirmed", lessons, "Event 2027-05-25 17:45"),
            mail("Kursprogramm Herbst", lessons),
            mail("Course cancelled", "Your place is cancelled.\n$lessons"),
        )

    @Test
    fun aDaysProgrammeStartsWithItsFirstLine() {
        val days = "DAY 1  Tuesday 14 September\n07:45  Coach leaves\nDAY 2  Wednesday 15 September\n09:30  Garden"
        check(
            mail("Your tour", "Your seats: 5A and 5B\n$days", "Event 2027-09-14 07:45"),
            mail("Town festival", "$days\nTickets are on sale now."),
        )
    }

    @Test
    fun aPlanOfPaymentsIsNoSeries() =
        check(
            mail("Booking confirmed", table("No|Date|Amount", "1|25.05.2027|CHF 50", "2|25.06.2027|CHF 50")),
            mail("Booking confirmed", "1  25.05.2027  23:59  send your papers\n2  25.06.2027  23:59  send your photo"),
        )

    @Test
    fun rowsThatHavePassedStillCountInTheNumbering() {
        val tonight = "1  20.01.2027  19:00\n2  27.01.2027  19:00"
        val running = "1  19.01.2027  09:00\n2  26.01.2027  09:00\n3  02.02.2027  09:00"
        check(
            mail("Booking confirmed", tonight, "Event 2027-01-20 19:00"),
            mail("Booking confirmed", running, "Event 2027-01-26 09:00"),
        )
    }
}
