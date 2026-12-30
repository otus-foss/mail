package com.otusfoss.mail.core.codes.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** When a one-time code ends, down to the minute. */
class CodeEndTest {
    @Test
    fun theNamedMinuteStillWorksAndTheCodeExpiresWhenItIsOver() {
        val end = codeEnd(at("2026-12-22T14:22:00Z"), 10.minutes)

        assertEquals(at("2026-12-22T14:32:00Z"), end.lastMinute)
        assertEquals(at("2026-12-22T14:33:00Z"), end.expiresAt)
    }

    @Test
    fun theSecondsOfAnArrivalDoNotMoveTheMinuteTheScreensName() {
        val end = codeEnd(at("2026-12-22T14:22:59.999Z"), 10.minutes)

        assertEquals(at("2026-12-22T14:32:00Z"), end.lastMinute)
    }

    @Test
    fun lifetimesOfHoursAndDaysCrossDaysAndYears() {
        assertEquals(at("2027-01-01T00:30:00Z"), codeEnd(at("2026-12-31T23:30:00Z"), 1.hours).lastMinute)
        assertEquals(at("2027-01-05T09:00:00Z"), codeEnd(at("2026-12-29T09:00:00Z"), 7.days).lastMinute)
    }

    @Test
    fun aMailThatNamesNoTimeIsOfferedForADay() {
        val arrived = at("2026-12-22T14:22:00Z")

        assertEquals(at("2026-12-23T14:22:00Z"), codeOfferedUntil(arrived, end = null))
    }

    @Test
    fun aMailThatNamesATimeIsOfferedUntilItExpiresAndNotLonger() {
        val arrived = at("2026-12-22T14:22:00Z")

        assertEquals(at("2026-12-22T14:33:00Z"), codeOfferedUntil(arrived, codeEnd(arrived, 10.minutes)))
        assertEquals(at("2026-12-25T14:23:00Z"), codeOfferedUntil(arrived, codeEnd(arrived, 3.days)))
    }

    private fun at(instant: String) = Instant.parse(instant)
}
