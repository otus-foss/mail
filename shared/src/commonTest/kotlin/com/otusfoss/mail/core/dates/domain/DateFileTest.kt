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

    private fun cancelling(event: MailDate) = FoundDates(listOf(event), listOf(CalledOff(fileBooking("t-1"))))

    private fun joined(
        booking: MailDate,
        file: MailDate,
    ) = found(booking).with(found(file)).dates.size == 1

    @Test
    fun aFileDateTheMailsWordsTakeBackIsLeftOut() {
        val off = FoundDates(withdrawals = listOf(Withdrawal(DateKind.Event, FRIDAY)))

        assertEquals(emptyList(), off.with(found(filed())).dates)
        assertEquals(listOf(filed(SATURDAY)), off.with(found(filed(SATURDAY))).dates)
    }

    @Test
    fun aFileThatCancelsWhatTheDataConfirmsGivesNothingForThatEventOnly() {
        val back = booked(SATURDAY).copy(booking = "R8")

        assertEquals(found(back), found(booked(), back).with(cancelling(filed())))
    }

    @Test
    fun aCancellingFileOfAnotherEventCallsItsOwnOff() {
        val read = found(booked()).with(cancelling(filed(SATURDAY)))

        assertEquals(found(booked()).copy(calledOff = listOf(CalledOff(fileBooking("t-1")))), read)
    }

    @Test
    fun aDateWithoutATimeIsTheFilesEventOnlyUnderItsTitle() {
        val day = booked().copy(time = null, title = "Zoo Birkental")

        assertEquals(true, joined(day, filed().copy(title = "ZOO BIRKENTAL")))
        assertEquals(false, joined(day, filed().copy(title = "Nachtfalter")))
        assertEquals(false, joined(day.copy(title = null), filed()))
        assertEquals(false, joined(booked(), filed().copy(time = null)))
        assertEquals(true, joined(day.copy(title = null), filed().copy(time = null)))
    }

    @Test
    fun startsAQuarterHourApartAreOneEventUnderAgreeingTitlesOrNone() {
        val doors = filed(time = LocalTime(19, 45)).copy(title = "Nachtfalter")

        assertEquals(true, joined(booked(), doors))
        assertEquals(true, joined(booked().copy(title = "nachtfalter"), doors))
        assertEquals(false, joined(booked().copy(title = "Zoo Birkental"), doors))
        assertEquals(false, joined(booked(), doors.copy(time = LocalTime(19, 44))))
        assertEquals(false, joined(booked(time = LocalTime(23, 55)), filed(SATURDAY, LocalTime(0, 5))))
    }

    @Test
    fun theBookedDateAtTheFilesOwnTimeIsTakenBeforeANearOne() {
        val doors = booked(time = LocalTime(19, 45))

        assertEquals(listOf(doors, booked().copy(uid = "t-1")), found(doors, booked()).with(found(filed())).dates)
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
