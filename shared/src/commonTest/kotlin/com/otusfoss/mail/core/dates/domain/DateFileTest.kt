package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals

private val FRIDAY = LocalDate(2027, 3, 12)
private val SATURDAY = LocalDate(2027, 3, 13)

class DateFileTest {
    private fun booked(
        day: LocalDate = FRIDAY,
        time: LocalTime = LocalTime(20, 0),
        offset: UtcOffset? = null,
    ) = MailDate(DateKind.Event, day, time, offset, booking = "R7", source = DateSource.Booking)

    private fun filed(
        day: LocalDate = FRIDAY,
        time: LocalTime = LocalTime(20, 0),
        offset: UtcOffset? = null,
    ) = booked(day, time, offset).copy(booking = fileBooking("t-1"), uid = "t-1")

    private fun found(vararg dates: MailDate) = FoundDates(dates.toList())

    private fun record(
        arrived: Long,
        read: FoundDates,
        sender: String = "example.ch",
    ) = DateRecord(DATE_FINDER_VERSION, arrived, sender, read)

    private fun counting(vararg records: Pair<String, DateRecord>) =
        datesThatCount(records.associate { MessageKey("ada", it.first) to it.second }, emptyMap())
            .mapKeys { it.key.emailId }

    @Test
    fun anEventTheBookingDataNamesTooStaysOneDateWithTheFilesUid() {
        assertEquals(listOf(booked().copy(uid = "t-1")), found(booked()).with(found(filed())).dates)
    }

    @Test
    fun thePlacesClockDecidesWhetherTwoTimesAreOneEvent() {
        val zurich = booked(offset = UtcOffset(hours = 1))
        val utc = filed(time = LocalTime(19, 0), offset = UtcOffset.ZERO)

        assertEquals(listOf(zurich.copy(uid = "t-1")), found(zurich).with(found(utc)).dates)
    }

    @Test
    fun anotherTimeIsAnotherDate() {
        val later = filed(day = SATURDAY)

        assertEquals(listOf(booked(), later), found(booked()).with(found(later)).dates)
    }

    @Test
    fun aBookingTheDataCallsOffIsNotAddedByItsFile() {
        val off = FoundDates(calledOff = listOf(CalledOff("R7", FRIDAY)))

        assertEquals(emptyList(), off.with(found(filed())).dates)
    }

    @Test
    fun aLaterFileOfTheSameUidMovesTheEvent() {
        val counted = counting("first" to record(1, found(filed())), "moved" to record(2, found(filed(SATURDAY))))

        assertEquals(mapOf("moved" to listOf(filed(SATURDAY))), counted)
    }

    @Test
    fun aLaterCancellationCallsTheEventOffAlsoWhereTheBookingDataNamedIt() {
        val off = FoundDates(calledOff = listOf(CalledOff(fileBooking("t-1"))))
        val named = found(booked()).with(found(filed()))

        assertEquals(emptyMap(), counting("first" to record(1, found(filed())), "off" to record(2, off)))
        assertEquals(emptyMap(), counting("first" to record(1, named), "off" to record(2, off)))
    }

    @Test
    fun anotherSendersFileChangesNothing() {
        val counted =
            counting(
                "first" to record(1, found(filed())),
                "other" to record(2, found(filed(SATURDAY)), sender = "example.com"),
            )

        assertEquals(setOf("first", "other"), counted.keys)
    }

    @Test
    fun aRecordKeepsWhatItsFileGaveOnce() {
        val record = record(1, FoundDates()).copy(file = DateFile("b1"))

        val read = record.withFile(found(filed()))

        assertEquals(true to false, record.awaitsFile to read.awaitsFile)
        assertEquals(found(filed()), read.found)
    }
}
