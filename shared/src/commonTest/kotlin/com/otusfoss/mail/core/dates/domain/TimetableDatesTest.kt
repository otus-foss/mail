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

    private fun timetable(vararg rows: String): String =
        rows
            .joinToString("", "<table>", "</table>") { row ->
                row.split("|").joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
            }.htmlToText(markCells = true)
}
