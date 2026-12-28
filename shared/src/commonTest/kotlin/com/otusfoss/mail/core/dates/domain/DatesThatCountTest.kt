package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DatesThatCountTest {
    private val ticket = "ticket" to record(1, leg(12))
    private val trip = "trip" to record(1, leg(12), leg(19))

    @Test
    fun aCancelledBookingLosesItsDate() {
        assertEquals(emptyMap(), daysThatCount(ticket, "cancelled" to record(2, calls = listOf(off(12)))))
        assertEquals(emptyMap(), daysThatCount(ticket, "cancelled" to record(2, calls = listOf(off()))))
        assertEquals(emptyMap(), daysThatCount(trip, "cancelled" to record(2, calls = listOf(off()))))
    }

    @Test
    fun aCallThatNamesADayNoDateIsOnTakesThemAll() {
        assertEquals(emptyMap(), daysThatCount(trip, "cancelled" to record(2, calls = listOf(off(30)))))
    }

    @Test
    fun aCallNamingTheDayNextToTheRealOneStillCallsTheBookingOff() {
        // An item that writes a UTC time can name the day before or after the printed one.
        listOf(11, 13).forEach { day ->
            assertEquals(emptyMap(), daysThatCount(ticket, "cancelled" to record(2, calls = listOf(off(day)))))
        }
        assertEquals(emptyMap(), daysThatCount(trip, "cancelled" to record(2, calls = listOf(off(11), off(18)))))
    }

    @Test
    fun aMovedBookingGivesOnlyItsNewDate() {
        assertEquals(mapOf("moved" to listOf(14)), daysThatCount(ticket, "moved" to record(2, leg(14))))
        assertEquals(mapOf("later" to listOf(12)), daysThatCount(ticket, "later" to record(2, leg(12, hour = 9))))
    }

    @Test
    fun aRepeatedDateStays() {
        assertEquals(
            mapOf("ticket" to listOf(12), "reminder" to listOf(12)),
            daysThatCount(ticket, "reminder" to record(2, leg(12))),
        )
        assertEquals(
            mapOf("trip" to listOf(12, 19), "reminder" to listOf(12)),
            daysThatCount(trip, "reminder" to record(2, leg(12))),
        )
    }

    @Test
    fun oneLegOfTwoMovesAndTheRepeatedOneStays() {
        assertEquals(
            mapOf("trip" to listOf(12), "moved" to listOf(12, 20)),
            daysThatCount(trip, "moved" to record(2, leg(12), leg(20))),
        )
        assertEquals(mapOf("moved" to listOf(20)), daysThatCount(trip, "moved" to record(2, leg(20))))
    }

    @Test
    fun oneLegOfTwoIsCancelled() {
        assertEquals(mapOf("trip" to listOf(12)), daysThatCount(trip, "off" to record(2, calls = listOf(off(19)))))
        assertEquals(
            mapOf("trip" to listOf(12), "off" to listOf(12)),
            daysThatCount(trip, "off" to record(2, leg(12), calls = listOf(off(19)))),
        )
    }

    @Test
    fun aBookingConfirmedAgainAfterACancellationShowsOnTheNewMail() {
        val cancelled = "cancelled" to record(2, calls = listOf(off(12)))

        assertEquals(mapOf("again" to listOf(12)), daysThatCount(ticket, cancelled, "again" to record(3, leg(12))))
    }

    @Test
    fun aBookingMovedAndMovedBackShowsOnTheLastMail() {
        assertEquals(
            mapOf("back" to listOf(12)),
            daysThatCount(ticket, "moved" to record(2, leg(14)), "back" to record(3, leg(12))),
        )
    }

    @Test
    fun aMailThatArrivedEarlierOrAtTheSameMomentTakesNothing() {
        val cancelled = record(1, calls = listOf(off(12)))

        assertEquals(mapOf("ticket" to listOf(12)), daysThatCount("ticket" to record(2, leg(12)), "off" to cancelled))
        assertEquals(mapOf("ticket" to listOf(12)), daysThatCount(ticket, "off" to cancelled))
        assertEquals(
            mapOf("a" to listOf(12), "b" to listOf(14)),
            daysThatCount("a" to record(1, leg(12)), "b" to record(1, leg(14))),
        )
    }

    @Test
    fun onlyTheSameSenderAndTheSameBookingTakeADateBack() {
        val moved = record(2, leg(14), sender = "other.example.ch")
        val unverified = record(2, calls = listOf(off()), sender = null)
        val another = record(2, leg(14, booking = "K2"), calls = listOf(off(booking = "K3")))

        assertEquals(mapOf("ticket" to listOf(12), "other" to listOf(14)), daysThatCount(ticket, "other" to moved))
        assertEquals(mapOf("ticket" to listOf(12)), daysThatCount(ticket, "spoofed" to unverified))
        assertEquals(mapOf("ticket" to listOf(12), "k2" to listOf(14)), daysThatCount(ticket, "k2" to another))
    }

    @Test
    fun aDateWithoutABookingIsNeverTakenBack() {
        val bill = "bill" to record(1, leg(12, booking = null))
        val next = "next" to record(2, leg(14, booking = null))

        assertEquals(mapOf("bill" to listOf(12), "next" to listOf(14)), daysThatCount(bill, next))
    }

    @Test
    fun anotherLoginsMailTakesNothing() {
        val records = mapOf(mailOf("e1") to record(1, leg(12)), mailOf("e2", "bob") to record(2, calls = listOf(off())))

        assertEquals(setOf(mailOf("e1")), datesThatCount(records, emptyMap()).keys)
    }

    @Test
    fun aDecisionWinsOverWhatWasFoundAndWhatWasTakenBack() {
        val records = mapOf(mailOf("e1") to record(1, leg(12)), mailOf("e2") to record(2, calls = listOf(off(12))))
        val kept = DateDecision(listOf(leg(13)), LocalDate(2027, 3, 13))

        assertEquals(mapOf(mailOf("e1") to listOf(leg(13))), datesThatCount(records, mapOf(mailOf("e1") to kept)))
    }

    @Test
    fun aDecisionThatLeavesTheDatesAsFoundLeavesWhatALaterMailTakesBack() {
        val records = mapOf(mailOf("e1") to record(1, leg(12)), mailOf("e2") to record(2, leg(14)))
        val asFound = DateDecision(dates = null, LocalDate(2027, 3, 14))

        assertEquals(
            datesThatCount(records, emptyMap()),
            datesThatCount(records, mapOf(mailOf("e1") to asFound, mailOf("e2") to asFound)),
        )
    }

    @Test
    fun aDecisionOnTheLaterMailDoesNotChangeWhatItTakesBack() {
        val records = mapOf(mailOf("e1") to record(1, leg(12)), mailOf("e2") to record(2, leg(14)))
        val removed = DateDecision(emptyList(), LocalDate(2027, 3, 14))

        assertEquals(emptyMap(), datesThatCount(records, mapOf(mailOf("e2") to removed)))
    }

    @Test
    fun aDecisionCountsWithoutItsRecordAndARemovedMailHasNoDate() {
        val kept = DateDecision(listOf(leg(13)), LocalDate(2027, 3, 13))
        val removed = DateDecision(emptyList(), LocalDate(2027, 3, 13))

        val dates =
            datesThatCount(
                mapOf(mailOf("e2") to record(1, leg(12))),
                mapOf(
                    mailOf("e1") to kept,
                    mailOf("e2") to removed,
                ),
            )

        assertEquals(mapOf(mailOf("e1") to listOf(leg(13))), dates)
    }

    @Test
    fun aReminderThatNamesTheDayAloneKeepsTheBookedHour() {
        val records =
            mapOf(mailOf("first") to record(1, leg(12)), mailOf("reminder") to record(2, leg(12, hour = null)))

        assertEquals(
            mapOf(mailOf("first") to listOf(leg(12)), mailOf("reminder") to listOf(leg(12))),
            datesThatCount(records, emptyMap()),
        )
    }
}
