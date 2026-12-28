package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeCalendarServer
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

private val ZURICH = TimeZone.of("Europe/Zurich")
private val NEW_YORK = TimeZone.of("America/New_York")
private val MAIL = MessageKey(ADA_LOGIN.id, "m1")

/** A concert that a booking gives with Zurich's winter offset. */
private val MARCH =
    MailDate(
        DateKind.Event,
        LocalDate(2027, 3, 12),
        LocalTime(20, 0),
        UtcOffset(hours = 1),
        source = DateSource.Booking,
    )

/** Moving a saved event across a clock change, and from another time zone than it was saved in. */
class JmapDateMoveTest {
    private fun calendar(
        server: FakeCalendarServer,
        zone: TimeZone = ZURICH,
    ) = JmapDateCalendar(server.connections) { zone }

    private fun date(of: MailDate) = CalendarDate(MAIL, of, sender = "example.org")

    private fun entry(of: MailDate) = CalendarEntry("Nachtfalter, live", of.span(ZURICH), "work")

    private fun FakeCalendarServer.text(name: String) =
        events
            .single()
            .getValue(name)
            .jsonPrimitive.content

    private fun FakeCalendarServer.start() = text("start")

    @Test
    fun aDayPastTheClockChangeKeepsTheHourOnTheServer() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(MARCH), entry(MARCH))
            val april = MARCH.movedTo(LocalDate(2027, 4, 2), MARCH.time, ZURICH)

            assertEquals(EventMove.Moved, calendar(server).move(date(april), from = MARCH))

            assertEquals("2027-04-02T20:00:00", server.start())
        }

    @Test
    fun anEventSavedAtHomeMovesWithItsDateAfterTravelling() =
        runTest {
            val server = FakeCalendarServer()
            val local = MARCH.copy(offset = null)
            calendar(server).save(date(local), entry(local))
            val later = local.movedTo(local.day, LocalTime(21, 0), NEW_YORK)

            val moved = calendar(server, NEW_YORK).move(date(later).copy(zone = ZURICH.id), from = local)

            assertEquals(EventMove.Moved, moved)
            assertEquals("2027-03-12T21:00:00", server.start())
            assertEquals(ZURICH.id, server.text("timeZone"))
        }

    @Test
    fun anEventMovedByHandStaysWhereItIsAfterTravelling() =
        runTest {
            val server = FakeCalendarServer()
            val local = MARCH.copy(offset = null)
            calendar(server).save(date(local), entry(local.copy(time = LocalTime(18, 0))))
            val later = local.movedTo(local.day, LocalTime(21, 0), NEW_YORK)

            val moved = calendar(server, NEW_YORK).move(date(later).copy(zone = ZURICH.id), from = local)

            assertEquals(EventMove.Left, moved)
            assertEquals("2027-03-12T18:00:00", server.start())
        }

    @Test
    fun aRecordFromBeforeZonesWereKeptIsReadOnThisDevicesClock() =
        runTest {
            val server = FakeCalendarServer()
            val local = MARCH.copy(offset = null)
            calendar(server).save(date(local), entry(local))
            val later = local.movedTo(local.day, LocalTime(21, 0), ZURICH)

            assertEquals(EventMove.Moved, calendar(server).move(date(later), from = local))
            assertEquals("2027-03-12T21:00:00", server.start())
        }

    @Test
    fun anEventChangedToTheFirstOfAnHourThatComesTwiceStaysThere() =
        runTest {
            val server = FakeCalendarServer()
            val second = MARCH.copy(day = LocalDate(2027, 10, 31), time = LocalTime(2, 30))
            val first = second.copy(offset = UtcOffset(hours = 2))
            calendar(server).save(date(second), entry(second))
            calendar(server).save(date(first), entry(first))

            val moved = calendar(server).move(date(second.copy(time = LocalTime(4, 0))), from = second)

            assertEquals(EventMove.Left, moved)
            assertEquals("2027-10-31T02:30:00", server.start())
        }
}
