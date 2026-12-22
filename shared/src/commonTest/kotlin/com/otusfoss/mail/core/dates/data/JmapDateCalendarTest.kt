package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventSave
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeCalendarServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.path
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val ZURICH = TimeZone.of("Europe/Zurich")
private val FRIDAY = LocalDate(2027, 3, 12)
private val CONCERT = MailDate(DateKind.Event, FRIDAY, LocalTime(20, 0), source = DateSource.Booking)
private val DEADLINE = MailDate(DateKind.Due, FRIDAY, source = DateSource.Booking)
private val MAIL = MessageKey(ADA_LOGIN.id, "m1")

/** A date that only the mail's calendar file gave. */
private val FILED = CONCERT.copy(booking = "ics:t-1", uid = "t-1")

class JmapDateCalendarTest {
    private fun calendar(server: FakeCalendarServer) = JmapDateCalendar(server.connections) { ZURICH }

    private fun date(of: MailDate = CONCERT) = CalendarDate(MAIL, of, sender = "example.org")

    private fun entry(
        of: MailDate = CONCERT,
        calendarId: String = "work",
        title: String = "Nachtfalter, live",
    ) = CalendarEntry(title, of.span(ZURICH), calendarId)

    private suspend fun writable(
        server: FakeCalendarServer,
        date: CalendarDate = date(),
    ) = assertIs<DateLookup.Writable>(calendar(server).find(date))

    private fun FakeCalendarServer.created(): JsonObject = set().path("create", "date")

    private fun JsonObject.text(name: String) = get(name)?.jsonPrimitive?.content

    @Test
    fun savingCreatesAnEventWithWhatTheUserSawAndNothingElse() =
        runTest {
            val server = FakeCalendarServer()
            val uid = assertNotNull(calendar(server).save(date(), entry(calendarId = "home")))
            val event = server.created()
            val written = setOf("@type", "uid", "title", "start", "timeZone", "showWithoutTime", "duration")
            assertEquals(written + "calendarIds", event.keys)
            assertEquals(uid.uid, event.text("uid"))
            assertEquals("Nachtfalter, live", event.text("title"))
            assertEquals("2027-03-12T20:00:00", event.text("start"))
            assertEquals("Europe/Zurich", event.text("timeZone"))
            assertEquals("PT1H", event.text("duration"))
            assertEquals("false", event.text("showWithoutTime"))
            assertEquals(setOf("home"), event.path("calendarIds").keys)
            assertEquals("false", server.set().text("sendSchedulingMessages"))
        }

    @Test
    fun aDeadlineIsAWholeDayThatBlocksNoTime() =
        runTest {
            val server = FakeCalendarServer()
            assertNotNull(calendar(server).save(date(DEADLINE), entry(DEADLINE)))
            val event = server.created()
            assertEquals("2027-03-12T00:00:00", event.text("start"))
            assertEquals("P1D", event.text("duration"))
            assertEquals("true", event.text("showWithoutTime"))
            assertEquals("free", event.text("freeBusyStatus"))
            assertNull(event["timeZone"])
        }

    @Test
    fun aStayOfThreeNightsTakesItsDays() =
        runTest {
            val server = FakeCalendarServer()
            val stay = CONCERT.copy(time = null, minutes = 4 * 24 * 60)
            assertNotNull(calendar(server).save(date(stay), entry(stay)))
            assertEquals("P4D", server.created().text("duration"))
        }

    @Test
    fun savingTwiceMakesOneEvent() =
        runTest {
            val server = FakeCalendarServer()
            val first = calendar(server).save(date(), entry())
            val second = calendar(server).save(date(), entry(title = "Concert", calendarId = "home"))
            assertEquals(first, second)
            val event = server.events.single()
            assertEquals("Concert", event.text("title"))
            assertEquals(setOf("home"), event.path("calendarIds").keys)
            assertNull(server.sets().last()["create"])
        }

    @Test
    fun aMovedBookingMovesItsEventAndKeepsTheUsersSettings() =
        runTest {
            val booked = CONCERT.copy(booking = "QX4TZ9")
            val server = FakeCalendarServer()
            calendar(server).save(date(booked), entry(booked))
            val later = booked.copy(day = LocalDate(2027, 3, 14))
            val reminder = CalendarDate(MessageKey(ADA_LOGIN.id, "m2"), later, sender = "example.org")
            assertEquals(EventState.Elsewhere, writable(server, reminder).event)
            assertNotNull(calendar(server).save(reminder, entry(later)))
            assertEquals("2027-03-14T20:00:00", server.events.single().text("start"))
            assertFalse("freeBusyStatus" in server.sets().last().path("update", "new"))
        }

    @Test
    fun theLookupSaysWhereTheEventIs() =
        runTest {
            val server = FakeCalendarServer()
            val before = writable(server)
            assertEquals(EventState.Missing, before.event)
            assertEquals("work", before.chosen.id)
            assertEquals(listOf("home", "work"), before.calendars.map { it.id })
            val uid = calendar(server).save(date(), entry(calendarId = "home"))
            val after = writable(server)
            assertEquals(EventState.AtDate, after.event)
            assertEquals(uid?.uid, after.uid)
            assertEquals("home", after.chosen.id)
        }

    @Test
    fun aWholeDayStartsWhereItsDateDoes() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(DEADLINE), entry(DEADLINE))
            assertEquals(EventState.AtDate, writable(server, date(DEADLINE)).event)
        }

    @Test
    fun aRecordedUidNamesTheEvent() =
        runTest {
            val stored = """{"id": "e1", "uid": "kept", "start": "2027-03-12T19:00:00", "timeZone": "Etc/UTC",
                "duration": "PT1H", "calendarIds": {"home": true}}"""
            val found = writable(FakeCalendarServer(stored = arrayOf(stored)), date().copy(uid = "kept"))
            // 19:00 UTC is 20:00 in Zurich, where the date starts.
            assertEquals("kept" to EventState.AtDate, found.uid to found.event)
        }

    @Test
    fun changingTheDateMovesAnEventThatStillStartsThere() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(), entry())
            val changed = CONCERT.movedTo(LocalDate(2027, 3, 19), LocalTime(21, 0), ZURICH)
            assertEquals(EventMove.Moved, calendar(server).move(date(changed), from = CONCERT))
            val event = server.events.single()
            assertEquals("2027-03-19T21:00:00", event.text("start"))
            assertEquals("PT1H", event.text("duration"))
            assertEquals(
                setOf("start", "timeZone", "showWithoutTime"),
                server
                    .sets()
                    .last()
                    .path("update", "new")
                    .keys,
            )
            // Trying again finds it where it belongs.
            assertEquals(EventMove.Moved, calendar(server).move(date(changed), from = CONCERT))
            assertEquals(2, server.sets().size)
        }

    @Test
    fun anEventTheUserMovedOrDeletedIsLeftAlone() =
        runTest {
            val server = FakeCalendarServer()
            val changed = CONCERT.movedTo(LocalDate(2027, 3, 19), LocalTime(20, 0), ZURICH)
            assertEquals(EventMove.Gone, calendar(server).move(date(changed), from = CONCERT))
            calendar(server).save(date(), entry(CONCERT.copy(time = LocalTime(18, 0))))
            assertEquals(EventMove.Left, calendar(server).move(date(changed), from = CONCERT))
            assertEquals(1, server.sets().size)
        }

    @Test
    fun removingTakesTheEventOutAlsoWhenItIsGoneAlready() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(), entry())
            assertEquals(EventRemoval.Removed, calendar(server).remove(date()))
            assertEquals(emptyList(), server.events)
            assertEquals(
                "new",
                server
                    .sets()
                    .last()
                    .getValue("destroy")
                    .jsonArray
                    .single()
                    .jsonPrimitive.content,
            )
            assertEquals(EventRemoval.Removed, calendar(server).remove(date()))
            assertEquals(2, server.sets().size)
        }

    @Test
    fun aRefusedChangeSaysSo() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(), entry())
            server.refused = setOf("CalendarEvent/set")
            val changed = CONCERT.movedTo(LocalDate(2027, 3, 19), LocalTime(20, 0), ZURICH)
            assertNull(calendar(server).save(date(), entry()))
            assertEquals(EventMove.Failed, calendar(server).move(date(changed), from = CONCERT))
            assertEquals(EventRemoval.Failed, calendar(server).remove(date()))
        }

    @Test
    fun aServerOutOfReachIsNotAnEmptyCalendar() =
        runTest {
            val server = FakeCalendarServer()
            server.down = true
            assertEquals(DateLookup.Unreachable, calendar(server).find(date()))
            assertNull(calendar(server).save(date(), entry()))
            assertEquals(EventMove.Failed, calendar(server).move(date(), from = CONCERT))
            assertEquals(EventRemoval.Failed, calendar(server).remove(date()))
        }

    @Test
    fun aLoginWithoutCalendarsIsNotAskedForAny() =
        runTest {
            // This server fails the test on any API call.
            val calendar = JmapDateCalendar(adaConnections()) { ZURICH }
            assertEquals(DateLookup.NoCalendars, calendar.find(date()))
            assertNull(calendar.save(date(), entry()))
            assertEquals(EventRemoval.Failed, calendar.remove(date()))
        }

    @Test
    fun anEntryUnderAFilesUidThatThisDeviceDidNotAddStaysAsItIs() =
        runTest {
            val server = FakeCalendarServer()
            val edited = FILED.copy(time = LocalTime(18, 0))
            calendar(server).save(date(FILED), entry(edited))

            assertEquals(false, writable(server, date(FILED)).ours)
            assertEquals(EventSave("t-1", written = false), calendar(server).save(date(FILED), entry(FILED)))
            val changed = edited.movedTo(LocalDate(2027, 3, 19), edited.time, ZURICH)
            assertEquals(EventMove.Left, calendar(server).move(date(changed), from = edited))
            assertEquals(EventRemoval.Kept, calendar(server).remove(date(FILED)))
            assertEquals(1, server.sets().size)
        }

    @Test
    fun anEventThisDeviceAddedUnderAFilesUidIsItsToChange() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(FILED), entry(FILED))
            val added = date(FILED).copy(written = true)

            assertEquals(true, writable(server, added).ours)
            assertEquals(EventRemoval.Removed, calendar(server).remove(added))
        }

    @Test
    fun aMailWithAFileFindsTheEventAnEarlierOneAddedUnderTheBooking() =
        runTest {
            val booked = CONCERT.copy(booking = "QX4TZ9")
            val server = FakeCalendarServer()
            val first = checkNotNull(calendar(server).save(date(booked), entry(booked)))
            val later = CalendarDate(MessageKey(ADA_LOGIN.id, "m2"), booked.copy(uid = "t-1"), sender = "example.org")

            val found = writable(server, later)

            assertEquals(first.uid to EventState.AtDate, found.uid to found.event)
            assertEquals(true, found.ours)
        }

    @Test
    fun anEventInUtcIsOnTheDevicesClock() =
        runTest {
            val server = FakeCalendarServer()
            calendar(server).save(date(), entry())

            assertEquals(EventState.AtDate, writable(server, date().copy(zone = "Etc/UTC")).event)
        }

    @Test
    fun calendarsThatOnlyReadTakeNoEvent() =
        runTest {
            val shared = """{"id": "team", "name": "Team", "myRights": {"mayReadItems": true}}"""
            val server = FakeCalendarServer(calendars = shared)
            assertEquals(DateLookup.ReadOnly, calendar(server).find(date()))
        }
}
