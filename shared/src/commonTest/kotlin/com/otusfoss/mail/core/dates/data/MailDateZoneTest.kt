package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class MailDateZoneTest {
    private var arrival: LocalDate? = null

    private fun read(
        start: String,
        zone: String,
        text: String = "",
        receivedAt: String = "2027-01-04T12:00:00Z",
    ): List<String> {
        val reader =
            MailDateReader(zone = { TimeZone.of(zone) }) { _, _, arrived, _ ->
                arrival = arrived
                emptyList()
            }
        val html = concert(start).replace("Thank you for your booking.", text)
        return reader
            .read(dateMail(html = html, receivedAt = receivedAt))
            .lines()
            .map { it.removeSuffix(" | The Paper Lanterns") }
    }

    @Test
    fun theDayAMailArrivedIsTheDevices() {
        val late = "2027-01-04T23:30:00Z"
        assertEquals(emptyList(), read("2027-01-04", "Europe/Zurich", receivedAt = late))
        assertEquals(LocalDate(2027, 1, 5), arrival)
        assertEquals(listOf("2027-01-04"), read("2027-01-04", "America/Los_Angeles", receivedAt = late))
        assertEquals(LocalDate(2027, 1, 4), arrival)
        read("2027-01-05", "Pacific/Auckland", receivedAt = "2027-01-04T11:30:00Z")
        assertEquals(LocalDate(2027, 1, 5), arrival)
    }

    @Test
    fun anInstantAroundMidnightTakesTheDevicesDay() {
        assertEquals(
            listOf("2027-02-13 | 00:30 | +13:00"),
            read("2027-02-12T11:30:00Z", "Pacific/Auckland", "Boarding 00:30"),
        )
        assertEquals(
            listOf("2027-02-11 | 23:30 | -08:00"),
            read("2027-02-12T07:30:00Z", "America/Los_Angeles", "Boarding 11:30 PM"),
        )
        assertEquals(
            listOf("2027-02-13 | 00:15 | +01:00"),
            read("2027-02-12T23:15:00Z", "Europe/Zurich", "Boarding 00:15"),
        )
        // The day differs and the mail prints neither clock.
        assertEquals(emptyList(), read("2027-02-12T11:30:00Z", "Pacific/Auckland"))
        assertEquals(emptyList(), read("2027-02-12T07:30:00Z", "America/Los_Angeles"))
        assertEquals(emptyList(), read("2027-02-12T23:15:00Z", "Europe/Zurich"))
    }

    @Test
    fun theOffsetIsTheOneOfThatDayWhenTheClocksChange() {
        assertEquals(
            listOf("2027-03-28 | 01:59 | +01:00"),
            read("2027-03-28T00:59:00Z", "Europe/Zurich", "Start 01:59"),
        )
        assertEquals(
            listOf("2027-03-28 | 03:00 | +02:00"),
            read("2027-03-28T01:00:00Z", "Europe/Zurich", "Start 03:00"),
        )
        assertEquals(
            listOf("2027-03-14 | 03:30 | -07:00"),
            read("2027-03-14T10:30:00Z", "America/Los_Angeles", "Start 3:30 AM"),
        )
        // 02:30 does not exist on that day, and a shop that prints it as written still counts.
        assertEquals(listOf("2027-03-28 | 02:30"), read("2027-03-28T02:30:00Z", "Europe/Zurich", "Start 02:30"))
    }
}
