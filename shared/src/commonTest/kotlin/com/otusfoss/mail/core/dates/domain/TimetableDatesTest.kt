package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.data.htmlToText
import kotlin.test.Test

/** Headings of days and times over rows, as a course or a lesson plan sets them out. */
class TimetableDatesTest {
    @Test
    fun theWholeTableSaysWhatItIsAboutNotTheRowsBesideOne() =
        check(
            mail(
                "Anmeldung",
                timetable(
                    "Datum|Zeit|Thema",
                    "5.10.2027|18:30|Puls",
                    "12.10.2027|18:30|Verbände",
                    "19.10.2027|18:30|Vergiftung",
                    "26.10.2027|18:30|Kein Kurs am Feiertag",
                ),
                "Event 2027-10-05 18:30",
            ),
        )

    @Test
    fun aRowThatIsOffSaysNothing() =
        check(
            mail(
                "This week",
                timetable(
                    "Class|Date|Time|Status",
                    "Choir|23 March|17:30|cancelled",
                    "Guitar|25 March|14:00|cancelled",
                ),
            ),
            mail(
                "Cette semaine",
                timetable("Cours|Date|Heure|Statut", "Solfège|23 mars|17 h 30|annulé", "Guitare|25 mars|14 h|annulé"),
            ),
            mail(
                "Your class",
                timetable("Class|Date|Time|Status", "Choir|23 March|17:30|cancelled", "Choir|30 March|17:30|booked"),
                "Event 2027-03-30 17:30",
            ),
        )

    @Test
    fun theDayOfTheBookingIsNotTheDayOfTheTrip() =
        check(
            mail("Your flight", timetable("Booking date|Departure|Arrival", "20 January 2027|09:30|12:00")),
            mail("Your flight", timetable("Date of booking|Departure|Arrival", "20 January 2027|09:30|12:00")),
        )

    @Test
    fun anArrivalIsNotTheHourATripStarts() =
        check(
            mail(
                "Your flight",
                timetable("Date|Departure|Arrival", "29 January 2027|09:30|12:00"),
                "Event 2027-01-29 09:30",
            ),
            mail(
                "Your flight",
                timetable("Date|Departure|Arrival", "29 January 2027||15:20"),
                "Event 2027-01-29",
            ),
        )

    @Test
    fun thePlaceATripLeavesFromHasItsHourInTheNextColumn() =
        check(
            mail(
                "Vos billets pour Briançon",
                timetable(
                    "Date|Départ|Heure|Arrivée|Heure|Train",
                    "sam. 7 août 2027|Paris|09:12|Valence|11:25|6107",
                    "sam. 7 août 2027|Valence|11:58|Briançon|16:03|autocar 81204",
                    "sam. 21 août 2027|Briançon|10:36|Paris|17:20|5790",
                ),
                "Event 2027-08-07 09:12",
            ),
        )

    @Test
    fun theHeadingsMayNameTheTimesThemselves() =
        check(
            mail(
                "Your booking to Bern",
                timetable("Date|Departure time|Arrival time", "7 August 2027|09:12|11:25"),
                "Event 2027-08-07 09:12",
            ),
        )

    @Test
    fun aRowWithACellTooManyGivesNoTime() =
        check(mail("Your tickets", timetable("Date|Time|Seats", "12 March 2027|14:00|18:00|B2")))

    @Test
    fun severalAppointmentsAreAVisitToo() =
        check(
            mail(
                "Your appointments",
                timetable("Date|Time|Status", "18 March 2027|10:00|Cancelled", "25 March 2027|10:00|Confirmed"),
                "Event 2027-03-25 10:00",
            ),
        )

    @Test
    fun aDayTheCardMarksOffIsNoDate() =
        check(
            *listOf("(cancelled)", "(to be confirmed)", "(provisional)", "(abgesagt)")
                .map { DateCase(it, "Date: 12 March 2027 $it\nTime: 10:30", subject = "Your appointment") }
                .toTypedArray(),
            mail("Your booking", "Date: tentative 12 March 2027\nTime: 10:30"),
            mail("Your appointment", "Date: 12 March 2027 (confirmed)\nTime: 10:30", "Event 2027-03-12 10:30"),
        )

    @Test
    fun aDeliveryOrADebitIsNoAppointment() =
        check(
            mail("Ihr Liefertermin", "Datum: 12.03.2027\nUhrzeit: 10:30"),
            mail("Ihre Abbuchung", "Datum: 12.03.2027\nUhrzeit: 10:30"),
            mail("Ihr Zahnarzttermin", "Datum: 12.03.2027\nUhrzeit: 10:30", "Event 2027-03-12 10:30"),
        )

    private fun timetable(vararg rows: String): String =
        rows
            .joinToString("", "<table>", "</table>") { row ->
                row.split("|").joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
            }.htmlToText(markCells = true)
}
