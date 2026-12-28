package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.data.show
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.fileBooking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A confirmation with a calendar file, and a reminder of the same booking without one. */
class FiledBookingEventsTest {
    private val concert = show("2027-03-12T20:00:00+01:00", number = "A17")
    private val file =
        FoundDates(
            listOf(
                MailDate(
                    DateKind.Event,
                    LocalDate(2027, 3, 12),
                    LocalTime(20, 0),
                    UtcOffset(hours = 1),
                    title = "The Paper Lanterns",
                    booking = fileBooking("a17@tickets"),
                    source = DateSource.Booking,
                    uid = "a17@tickets",
                ),
            ),
        )

    @Test
    fun theReminderKnowsTheEventSavedUnderTheFilesUid() =
        bookings {
            arrive(CONFIRMATION, concert, file)
            save(CONFIRMATION, day = 12)

            arrive(REMINDER, concert)
            open(REMINDER, day = 12)
            assertTrue(isSaved(REMINDER, day = 12))
            save(REMINDER, day = 12)
            assertEquals(listOf(12), eventDays())

            remove(REMINDER, day = 12)
            assertEquals(emptyList(), eventDays(), "This device added it, so it may take it out")
        }

    @Test
    fun aFileTheUserImportedStaysTheirs() =
        bookings(IMPORTED) {
            arrive(CONFIRMATION, concert, file)
            arrive(REMINDER, concert)
            open(REMINDER, day = 12)
            assertTrue(isSaved(REMINDER, day = 12))
            remove(REMINDER, day = 12)

            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun aSecondFileOfTheBookingFindsTheEventOfTheFirst() =
        bookings {
            arrive(CONFIRMATION, concert, file)
            save(CONFIRMATION, day = 12)

            arrive(REMINDER, concert, FoundDates(file.dates.map { it.copy(uid = "again@tickets") }))
            open(REMINDER, day = 12)
            assertTrue(isSaved(REMINDER, day = 12))
            save(REMINDER, day = 12)

            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun aFileTheUserImportedStaysTheirsOnceItsMailIsGone() =
        bookings(IMPORTED) {
            arrive(CONFIRMATION, concert, file)
            arrive(REMINDER, concert)
            open(REMINDER, day = 12)
            drop(CONFIRMATION)

            open(REMINDER, day = 12)
            remove(REMINDER, day = 12)
            move(REMINDER, day = 12, to = 14)

            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun anotherSendersFileOfTheSameUidLeavesTheEvent() =
        bookings {
            arrive(CONFIRMATION, concert, file)
            save(CONFIRMATION, day = 12)

            val later = FoundDates(file.dates.map { it.copy(day = LocalDate(2027, 3, 19)) })
            val data = show("2027-03-19T20:00:00+01:00", number = "A17")
            arrive(REMINDER, data, later, sender = "stranger.example")
            open(REMINDER, day = 19)
            save(REMINDER, day = 19)

            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun theReminderStillTakesOutTheAddedEventOnceTheConfirmationIsGone() =
        bookings {
            arrive(CONFIRMATION, concert, file)
            save(CONFIRMATION, day = 12)
            arrive(REMINDER, concert)
            open(REMINDER, day = 12)
            drop(CONFIRMATION)

            remove(REMINDER, day = 12)

            assertEquals(emptyList(), eventDays())
        }

    @Test
    fun aTicketImportedAgainAfterTheAddedEventWasDeletedStaysTheUsers() =
        bookings {
            arrive(CONFIRMATION, concert, file)
            save(CONFIRMATION, day = 12)
            calendarHolds(IMPORTED)

            open(CONFIRMATION, day = 12)
            remove(CONFIRMATION, day = 12)

            assertEquals(listOf(12), eventDays())
        }

    private companion object {
        const val CONFIRMATION = "confirmation"
        const val REMINDER = "reminder"

        const val IMPORTED = """{"id": "e1", "uid": "a17@tickets", "start": "2027-03-12T20:00:00",
            "timeZone": "Europe/Zurich", "duration": "PT1H", "calendarIds": {"work": true}}"""
    }
}
