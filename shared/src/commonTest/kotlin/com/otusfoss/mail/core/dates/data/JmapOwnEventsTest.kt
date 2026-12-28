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
import com.otusfoss.mail.testing.CALENDAR_SESSION
import com.otusfoss.mail.testing.FakeCalendarServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.answerEach
import com.otusfoss.mail.testing.onlyCall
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

/** A date that only the mail's calendar file gave. */
private val FILED = CONCERT.copy(booking = "ics:t-1", uid = "t-1")
private val FILED_DATE = DATE.copy(date = FILED)

/**
 * An event that is the user's own is neither moved, removed, nor rewritten: one they made a meeting
 * or a series, and one under a file's uid that this device did not add.
 */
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

    @Test
    fun anEntryUnderAFilesUidThatThisDeviceDidNotAddStaysAsItIs() =
        runTest {
            val server = FakeCalendarServer()
            val edited = FILED.copy(time = LocalTime(18, 0))
            calendar(server).save(FILED_DATE, CalendarEntry("Imported", edited.span(ZURICH), "work"))
            val changed = edited.movedTo(LocalDate(2027, 3, 19), edited.time, ZURICH)
            val entry = CalendarEntry("Another title", FILED.span(ZURICH), "home")

            assertFalse(assertIs<DateLookup.Writable>(calendar(server).find(FILED_DATE)).ours)
            assertEquals(EventSave("t-1", written = false), calendar(server).save(FILED_DATE, entry))
            assertEquals(EventMove.Left, calendar(server).move(DATE.copy(date = changed), from = edited))
            assertEquals(EventRemoval.Kept, calendar(server).remove(FILED_DATE))
            assertEquals(1, server.sets().size)
        }

    @Test
    fun anEventThisDeviceAddedUnderAFilesUidIsItsToChange() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(FILED_DATE, CalendarEntry("Nachtfalter", FILED.span(ZURICH), "work"))
            val added = FILED_DATE.copy(written = true)

            assertTrue(assertIs<DateLookup.Writable>(calendar(server).find(added)).ours)
            assertEquals(EventRemoval.Removed, calendar(server).remove(added))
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

    @Test
    fun guestsAddedBetweenTheLookAndTheRemovalKeepTheEvent() =
        runTest {
            var guests = ""
            val connections =
                adaConnections(CALENDAR_SESSION) { body ->
                    if ("CalendarEvent/set" in body) {
                        assertEquals("\"before\"", onlyCall(body)["ifInState"].toString())
                        guests = ", $GUESTS"
                        """{"methodResponses": [["error", {"type": "stateMismatch"}, "c0"]]}"""
                    } else {
                        answerEach(body) { method, _, _ -> overtaken(method, guests) }
                    }
                }

            assertEquals(EventRemoval.Kept, JmapDateCalendar(connections) { ZURICH }.remove(DATE.copy(uid = "kept")))
        }

    private fun overtaken(
        method: String,
        guests: String,
    ): String =
        when (method) {
            "Calendar/get" -> """{"state": "c", "list": [{"id": "work", "name": "Work"}]}"""

            "CalendarEvent/query" -> """{"queryState": "q", "ids": ["e1"], "position": 0}"""

            else -> """{"state": "${if (guests.isEmpty()) "before" else "after"}", "list": [{"id": "e1", "uid": "kept",
                "start": "2027-03-12T20:00:00", "timeZone": "Europe/Zurich", "calendarIds": {"work": true}$guests}]}"""
        }

    private companion object {
        const val ACCOUNT = "d333333"
    }
}
