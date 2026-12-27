package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.data.show
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** One booking for two rehearsals on one day, 9:00 and 15:00, which only their times tell apart. */
class SessionEventsTest {
    private fun rehearsals(number: String = "") =
        """{"@type":"EventReservation"$number,"reservationFor":[${session(9)},${session(15)}]}"""

    private fun session(hour: Int): String {
        val start = "2027-03-12T${"$hour".padStart(2, '0')}:00:00+01:00"
        return """{"@type":"Event","name":"Studio rehearsal","startDate":"$start"}"""
    }

    @Test
    fun theLaterSessionLeavesTheEventOfTheMovedOneAlone() =
        bookings {
            arrive(MAIL, rehearsals())
            save(MAIL, day = 12, hour = 9)
            move(MAIL, day = 12, to = 13, hour = 9)

            open(MAIL, day = 12, hour = 15)
            assertFalse(isSaved(MAIL, day = 12, hour = 15))
            assertTrue(isSaved(MAIL, day = 13, hour = 9))

            save(MAIL, day = 12, hour = 15)
            assertEquals(listOf(12, 13), eventDays())
            remove(MAIL, day = 12, hour = 15)
            assertEquals(listOf(13), eventDays())
        }

    @Test
    fun bothSessionsAreEventsOfTheirOwnUnderOneNumberAndTheReminderKnowsIts() =
        bookings {
            val number = ",\"reservationNumber\":\"R-7\""
            arrive(MAIL, rehearsals(number))
            save(MAIL, day = 12, hour = 9)
            save(MAIL, day = 12, hour = 15)
            assertEquals(listOf(12, 12), eventDays())

            arrive("reminder", """{"@type":"EventReservation"$number,"reservationFor":${session(15)}}""")
            open("reminder", day = 12)
            assertTrue(isSaved("reminder", day = 12))
            remove("reminder", day = 12)

            open(MAIL, day = 12, hour = 9)
            assertTrue(isSaved(MAIL, day = 12, hour = 9))
            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun aSecondShowAddedToTheDayStillFindsTheSavedFirstOne() =
        bookings {
            val first = show("2027-03-12T20:00:00+01:00")
            val other = show("2027-03-15T20:00:00+01:00")
            arrive(MAIL, "[$first,$other]")
            save(MAIL, day = 12)

            arrive("update", "[$first,$other,${show("2027-03-12T22:00:00+01:00")}]")
            save("update", day = 12, hour = 20)

            assertEquals(listOf(12), eventDays())
        }

    private companion object {
        const val MAIL = "confirmation"
    }
}
