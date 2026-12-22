package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** When a one-time code ends, down to the minute and through the hours a zone changes. */
class CodeEndTest {
    private val zurich = TimeZone.of("Europe/Zurich")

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

    @Test
    fun anArrivalIsReadInTheZoneOfTheDevice() {
        val arrived = ReceivedAt("2026-12-22", "14:22")

        assertEquals(at("2026-12-22T13:22:00Z"), arrived.arrivalIn(zurich))
        assertEquals(at("2026-12-22T14:22:00Z"), arrived.arrivalIn(TimeZone.UTC))
    }

    @Test
    fun theRepeatedHourOfAutumnTakesTheLaterMoment() {
        // The clocks go back from 3:00 to 2:00 on 25 October 2026, so 2:30 happens twice.
        assertEquals(at("2026-10-25T01:00:00Z"), ReceivedAt("2026-10-25", "02:00").arrivalIn(zurich))
        assertEquals(at("2026-10-25T01:30:00Z"), ReceivedAt("2026-10-25", "02:30").arrivalIn(zurich))
        assertEquals(at("2026-10-25T01:59:00Z"), ReceivedAt("2026-10-25", "02:59").arrivalIn(zurich))
        // Outside that hour there is only one moment, in summer time before it and winter time after.
        assertEquals(at("2026-10-24T23:59:00Z"), ReceivedAt("2026-10-25", "01:59").arrivalIn(zurich))
        assertEquals(at("2026-10-25T02:00:00Z"), ReceivedAt("2026-10-25", "03:00").arrivalIn(zurich))
    }

    @Test
    fun theSkippedHourOfSpringStillGivesAMoment() {
        // 2:30 does not exist on 28 March 2027; a list loaded in another zone could still name it.
        assertEquals(at("2027-03-28T01:30:00Z"), ReceivedAt("2027-03-28", "02:30").arrivalIn(zurich))
    }

    @Test
    fun aDateThatDoesNotReadHasNoMoment() {
        assertNull(ReceivedAt("", "").arrivalIn(zurich))
        assertNull(ReceivedAt("2026-13-40", "14:22").arrivalIn(zurich))
        assertNull(ReceivedAt("2026-12-22", "25:99").arrivalIn(zurich))
    }

    private fun at(instant: String) = Instant.parse(instant)
}
