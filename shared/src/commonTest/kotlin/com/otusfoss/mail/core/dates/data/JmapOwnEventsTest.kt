package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventSave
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val ZURICH = TimeZone.of("Europe/Zurich")
private val CONCERT = MailDate(DateKind.Event, LocalDate(2027, 3, 12), LocalTime(20, 0), source = DateSource.Booking)
private val DATE = CalendarDate(MessageKey(ADA_LOGIN.id, "m1"), CONCERT, sender = "example.org")
private const val GUESTS =
    """"participants": {"bo": {"@type": "Participant", "calendarAddress": "mailto:bo@example.org"}}"""
private const val SERIES = """"recurrenceRule": {"@type": "RecurrenceRule", "frequency": "weekly"}"""
private const val SERIES_OF_OLD = """"recurrenceRules": [{"@type": "RecurrenceRule", "frequency": "weekly"}]"""

/** An event the user made a meeting or a series is theirs: the app neither moves, removes, nor rewrites it. */
class JmapOwnEventsTest {
    @Test
    fun aMeetingStaysAsItIs() = leftAlone(GUESTS)

    @Test
    fun aSeriesStaysAsItIs() = leftAlone(SERIES)

    @Test
    fun aSeriesUnderTheOlderNameStaysAsItIs() = leftAlone(SERIES_OF_OLD)

    @Test
    fun anEventWithEmptyPropertiesIsStillTheApps() =
        runTest {
            val server =
                server(
                    """"participants": {}, "recurrenceRule": null, "recurrenceRules": [], "recurrenceOverrides": {}""",
                )

            assertTrue(assertIs<DateLookup.Writable>(calendar(server).find(DATE)).ours)
            assertEquals(EventRemoval.Removed, calendar(server).remove(DATE))
        }

    private fun leftAlone(more: String) =
        runTest {
            val server = server(more)
            val later = DATE.copy(date = CONCERT.movedTo(LocalDate(2027, 3, 19), CONCERT.time, ZURICH))
            val entry = CalendarEntry("Another title", later.date.span(ZURICH), "home")

            assertFalse(assertIs<DateLookup.Writable>(calendar(server).find(DATE)).ours)
            assertEquals(EventMove.Left, calendar(server).move(later, from = CONCERT))
            assertEquals(EventRemoval.Kept, calendar(server).remove(DATE))
            assertEquals(EventSave(DATE.newUid(ACCOUNT), written = false), calendar(server).save(later, entry))

            assertEquals(emptyList(), server.sets())
        }

    private fun calendar(server: FakeCalendarServer) = JmapDateCalendar(server.connections) { ZURICH }

    /** A server with the concert's event, which also has [more]. */
    private fun server(more: String) =
        FakeCalendarServer(
            "",
            """{"id": "e1", "uid": "${DATE.newUid(ACCOUNT)}", "start": "2027-03-12T20:00:00",
            "timeZone": "Europe/Zurich", "calendarIds": {"work": true}, $more}""",
        )

    private companion object {
        const val ACCOUNT = "d333333"
    }
}
