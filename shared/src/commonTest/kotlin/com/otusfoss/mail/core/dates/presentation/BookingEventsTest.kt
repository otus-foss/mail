package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.data.show
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A two-day festival under one booking number: the confirmation names both days, the reminder the
 * first alone. Each day is one event, whichever mail saves, moves, or removes it, and in whichever
 * order the two are read.
 */
class BookingEventsTest {
    @Test
    fun theReminderKnowsTheDayTheConfirmationSaved() =
        bookings {
            confirmationArrives()
            save(CONFIRMATION, day = 12)
            save(CONFIRMATION, day = 13)

            reminderArrives()
            open(REMINDER, day = 12)

            assertTrue(isSaved(REMINDER, day = 12))
            assertEquals(listOf(12, 13), eventDays())
        }

    @Test
    fun theConfirmationKnowsTheDayTheReminderSaved() =
        bookings {
            reminderArrives()
            save(REMINDER, day = 12)

            confirmationArrives()
            open(CONFIRMATION, day = 12)
            open(CONFIRMATION, day = 13)

            assertTrue(isSaved(CONFIRMATION, day = 12))
            assertFalse(isSaved(CONFIRMATION, day = 13))

            save(CONFIRMATION, day = 13)
            assertEquals(listOf(12, 13), eventDays())
        }

    @Test
    fun savingFromBothMailsMakesOneEvent() =
        bookings {
            reminderArrives()
            confirmationArrives()

            save(CONFIRMATION, day = 12)
            save(REMINDER, day = 12)

            assertEquals(listOf(12), eventDays())
        }

    @Test
    fun aChangeInTheReminderMovesTheEventTheConfirmationSaved() =
        bookings {
            confirmationArrives()
            save(CONFIRMATION, day = 12)
            reminderArrives()
            open(REMINDER, day = 12)

            move(REMINDER, day = 12, to = 19)

            assertEquals(listOf(19), eventDays())
        }

    @Test
    fun aChangeInTheConfirmationMovesTheEventTheReminderSaved() =
        bookings {
            reminderArrives()
            save(REMINDER, day = 12)
            confirmationArrives()
            open(CONFIRMATION, day = 12)

            move(CONFIRMATION, day = 12, to = 19)

            assertEquals(listOf(19), eventDays())
        }

    @Test
    fun aRemovalInTheReminderTakesTheEventTheConfirmationSaved() =
        bookings {
            confirmationArrives()
            save(CONFIRMATION, day = 12)
            save(CONFIRMATION, day = 13)
            reminderArrives()
            open(REMINDER, day = 12)

            remove(REMINDER, day = 12)

            assertEquals(listOf(13), eventDays())
        }

    @Test
    fun aRemovalInTheConfirmationTakesTheEventTheReminderSaved() =
        bookings {
            reminderArrives()
            save(REMINDER, day = 12)
            confirmationArrives()
            open(CONFIRMATION, day = 12)

            remove(CONFIRMATION, day = 12)

            assertEquals(emptyList(), eventDays())
        }

    @Test
    fun theSecondDaysReminderLeavesTheFirstDaysEventWhereItIs() =
        bookings {
            reminderArrives()
            save(REMINDER, day = 12)
            confirmationArrives()
            secondReminderArrives()

            save(SECOND_REMINDER, day = 13)

            assertEquals(listOf(12, 13), eventDays())
        }

    private fun BookingScene.confirmationArrives() = arrive(CONFIRMATION, "[${day(12)},${day(13)}]")

    private fun BookingScene.reminderArrives() = arrive(REMINDER, day(12))

    private fun BookingScene.secondReminderArrives() = arrive(SECOND_REMINDER, day(13))

    private fun day(day: Int) = show("2027-03-${day}T20:00:00+01:00")

    private companion object {
        const val CONFIRMATION = "confirmation"
        const val REMINDER = "reminder"
        const val SECOND_REMINDER = "second reminder"
    }
}
