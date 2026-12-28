package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.testing.FakeCalendarServer
import com.otusfoss.mail.testing.fileEvent
import com.otusfoss.mail.testing.mailMessage
import com.otusfoss.mail.testing.path
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Who a mailed file may speak for, and what a card may change after the calendar moved on. */
class JmapInviteRulesTest {
    private val stored = """"id":"e1","calendarIds":{"home":true},"updated":"2027-01-03T08:00:00Z","""
    private val meeting = """"organizerCalendarAddress":"mailto:ruby@example.org",
        "participants":{"me":{"calendarAddress":"mailto:ada@example.org","participationStatus":"needs-action"},
        "bob":{"calendarAddress":"mailto:bob@example.org"}},"""

    private fun source(sender: String) =
        InviteFile(
            mailMessage("m1", sender = MailSender("", sender)),
            MailAttachment("invite.ics", "text/calendar", 900, "ics"),
        )

    private fun invites(server: FakeCalendarServer) =
        JmapInvites(server.connections, { Instant.parse("2027-01-05T08:00:00Z") }, { TimeZone.of("Europe/Zurich") })

    private suspend fun find(
        server: FakeCalendarServer,
        sender: String = "ruby@example.org",
    ): Invite = assertNotNull(invites(server).find(source(sender)))

    @Test
    fun aFileWithoutAnOrganizerAsksForNoAnswerAndIsKeptWithoutItsGuests() =
        runTest {
            val guests = """"participants":{"me":{"calendarAddress":"mailto:ada@example.org"},
                "bob":{"calendarAddress":"mailto:bob@example.org"}},"recurrenceRule":{"frequency":"weekly"},
                "recurrenceOverrides":{"2027-03-19T20:00:00":{"participants/eve":{},"title":"Moved"}},"""
            val server = FakeCalendarServer(fileEvent(more = guests + """"method":"request","""))

            assertEquals(InviteKind.Event, find(server, "eve@example.org").kind)
            assertTrue(invites(server).save(source("eve@example.org"), "home", answer = null))

            val set = server.set()
            assertFalse(
                set
                    .getValue("sendSchedulingMessages")
                    .jsonPrimitive.content
                    .toBoolean(),
            )
            val event = set.path("create", "invite")
            assertTrue("participants" !in event)
            val date = event.path("recurrenceOverrides", "2027-03-19T20:00:00")
            assertEquals(setOf("title"), date.keys)
        }

    @Test
    fun onlyTheOrganizerChangesOrCallsOffAnOrganizedMeeting() =
        runTest {
            for (method in listOf("request", "cancel")) {
                val forged = fileEvent(title = "Forged", more = meeting + """"method":"$method","sequence":9,""")
                val server = FakeCalendarServer(forged, fileEvent(more = stored + meeting))

                val invite = find(server, "eve@example.org")

                val kind = if (method == "request") InviteKind.Invitation else InviteKind.Event
                assertEquals(kind to "Nachtfalter", invite.kind to invite.title)
                assertFalse(invite.removable)
                assertFalse(invites(server).remove(source("eve@example.org"), seen = invite))
                assertTrue(server.sets().isEmpty())
            }
        }

    @Test
    fun aRequestSentByAnotherAddressCanBeAnsweredAndInvitesNobody() =
        runTest {
            val server = FakeCalendarServer(fileEvent(more = meeting + """"method":"request","""))

            val invite = find(server, "team@example.org")

            assertEquals(InviteKind.Invitation to "ruby@example.org", invite.kind to invite.replyTo)
            assertNull(find(server).replyTo)
            val source = source("team@example.org")
            assertTrue(invites(server).save(source, "home", InviteAnswer.Accepted, seen = invite))
            val event = server.set().path("create", "invite")
            // Naming somebody else as organizer is what makes the server reply instead of inviting.
            assertEquals("mailto:ruby@example.org", event.getValue("organizerCalendarAddress").jsonPrimitive.content)
            val me = event.path("participants", "me").getValue("participationStatus").jsonPrimitive
            assertEquals("accepted", me.content)
            assertTrue("participationStatus" !in event.path("participants", "bob"))
        }

    @Test
    fun aRequestForAStoredMeetingOfThatOrganizerChangesOnlyTheUsersStatus() =
        runTest {
            val forged = fileEvent(title = "Forged", more = meeting + """"method":"request","sequence":9,""")
            val server = FakeCalendarServer(forged, fileEvent(more = stored + meeting))

            val invite = find(server, "team@example.org")
            assertTrue(invites(server).save(source("team@example.org"), "home", InviteAnswer.Declined, seen = invite))

            assertEquals("ruby@example.org", invite.replyTo)
            val patch = server.set().path("update", "e1")
            assertEquals(setOf("participants/me/participationStatus"), patch.keys)
        }

    @Test
    fun aStoredMeetingOfAnotherOrganizerTakesNoAnswer() =
        runTest {
            val other = meeting.replace("mailto:ruby@example.org", "mailto:mallory@example.org")
            val server =
                FakeCalendarServer(
                    fileEvent(more = other + """"method":"request","""),
                    fileEvent(
                        more =
                            stored + meeting,
                    ),
                )

            val invite = find(server, "mallory@example.org")

            assertEquals(InviteKind.Event to null, invite.kind to invite.replyTo)
            // The card offers no answer, and what it can send for such an event changes nothing.
            assertFalse(invites(server).save(source("mallory@example.org"), "home", answer = null))
            assertTrue(server.sets().isEmpty())
        }

    @Test
    fun anEventThatRepeatsInTheCalendarStaysUnlessItWasCalledOff() =
        runTest {
            val weekly = """"recurrenceRule":{"frequency":"weekly"},"""
            val server = FakeCalendarServer(fileEvent(), fileEvent(more = stored + weekly))

            assertFalse(find(server).removable)
            assertFalse(invites(server).remove(source("ruby@example.org")))
            assertEquals(1, server.events.size)
        }

    @Test
    fun anEventPutBackSinceTheCardShowedItCancelledStays() =
        runTest {
            val cancelled = find(FakeCalendarServer(fileEvent(more = """"method":"cancel",""")))
            assertEquals(InviteKind.Cancelled, cancelled.kind)
            val server =
                FakeCalendarServer(fileEvent(more = """"method":"cancel","""), fileEvent(more = stored + NEWER))

            assertFalse(invites(server).remove(source("ruby@example.org"), seen = cancelled))
            assertEquals(1, server.events.size)
        }

    @Test
    fun noAnswerGoesOutForATimeTheCardDoesNotShow() =
        runTest {
            val file = fileEvent(more = meeting + """"method":"request",""")
            val shown = find(FakeCalendarServer(file))
            val noon = fileEvent(start = "2027-03-12T12:00:00", more = stored + meeting + """"sequence":1,""")
            val server = FakeCalendarServer(file, noon)

            val source = source("ruby@example.org")
            assertFalse(invites(server).save(source, "home", InviteAnswer.Accepted, seen = shown))
            assertTrue(server.sets().isEmpty())
        }

    @Test
    fun aMeetingPastMidnightIsCheckedUntilItEnds() =
        runTest {
            val server = FakeCalendarServer(fileEvent(start = "2027-03-12T23:00:00", more = meeting))

            find(server)

            assertEquals("2027-03-14T00:00:00", server.searched("before").last())
        }

    @Test
    fun aDateMovedByMonthsIsSearchedWhereItWentTo() =
        runTest {
            val date = """"recurrenceId":"2027-03-12T20:00:00","recurrenceIdTimeZone":"Europe/Zurich","""
            val series =
                fileEvent(
                    more =
                        stored + """"recurrenceRule":{"frequency":"weekly"},""" +
                            """"recurrenceOverrides":{"2027-03-12T20:00:00":{"start":"2027-06-20T20:00:00"}},""",
                )
            val server = FakeCalendarServer(fileEvent(more = date), series)

            find(server)

            assertTrue("2027-05-20T00:00:00" in server.searched("after"))
        }

    @Test
    fun anOccurrenceGivenInUtcIsTheStoredOne() =
        runTest {
            val utc = """"recurrenceId":"2027-03-12T19:00:00","recurrenceIdTimeZone":"Etc/UTC","""
            val local = """"recurrenceId":"2027-03-12T20:00:00","""
            val server = FakeCalendarServer(fileEvent(more = utc), fileEvent(more = stored + local))

            assertTrue(find(server).stored)
        }

    @Test
    fun aFileNamingTheUserAsOrganizerShowsNoCard() =
        runTest {
            val own = """"organizerCalendarAddress":"mailto:ada@example.org","""
            val server = FakeCalendarServer(fileEvent(more = own))

            assertNull(invites(server).find(source("eve@example.org")))
        }

    private fun FakeCalendarServer.searched(bound: String): List<String> =
        calls
            .filter { it.first == "CalendarEvent/query" }
            .mapNotNull {
                val filter = it.second.getValue("filter").jsonObject
                val conditions = filter["conditions"]?.jsonArray?.map { one -> one.jsonObject } ?: listOf(filter)
                conditions.firstNotNullOfOrNull { one -> one[bound]?.jsonPrimitive?.content }
            }

    @Test
    fun anEventStillRunningInTheHourThatComesTwiceIsNotOver() =
        runTest {
            // Ends at 1:45 UTC, shown as 2:45 after the clocks went back. At 0:55 UTC it is 2:55 before that.
            val server = FakeCalendarServer(fileEvent(start = "2027-10-31T02:15:00", duration = "PT1H30M"))
            val running =
                JmapInvites(server.connections, { Instant.parse("2027-10-31T00:55:00Z") }) {
                    TimeZone.of("Europe/Zurich")
                }

            assertEquals(InviteKind.Event, running.find(source("ruby@example.org"))?.kind)
        }

    private companion object {
        const val NEWER = """"sequence":1,"""
    }
}
