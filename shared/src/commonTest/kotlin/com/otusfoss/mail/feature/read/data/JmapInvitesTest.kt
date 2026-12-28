package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.feature.read.domain.EventClock
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.testing.FakeCalendarServer
import com.otusfoss.mail.testing.mailMessage
import com.otusfoss.mail.testing.path
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class JmapInvitesTest {
    private val martin = MailSender("Martin", "martin@example.org")
    private val source =
        InviteFile(mailMessage("m1", sender = martin), MailAttachment("invite.ics", "text/calendar", 900, "ics"))

    private fun invites(server: FakeCalendarServer) =
        JmapInvites(
            server.connections,
            { Instant.parse("2026-10-12T08:00:00Z") },
            { TimeZone.of("Europe/Zurich") },
        )

    private suspend fun find(server: FakeCalendarServer): Invite = assertNotNull(invites(server).find(source))

    @Test
    fun aNewInviteGoesToTheDefaultCalendarAndShowsTheDayAroundIt() =
        runTest {
            val lunch = event("lunch", start = "2026-10-14T12:30:00", more = """"title": "Lunch", """)
            val free = event("free", start = "2026-10-14T09:00:00", more = """"freeBusyStatus": "free", """)
            val off = event("off", start = "2026-10-14T10:00:00", more = """"status": "cancelled", """)
            val hidden = event("hidden", start = "2026-10-14T11:00:00", calendar = "someone-elses")
            val draft = event("draft", start = "2026-10-14T14:00:00", more = """"isDraft": true, """)
            val invite = find(FakeCalendarServer(review(), lunch, free, off, hidden, draft))
            assertEquals(InviteKind.Invitation, invite.kind)
            assertEquals("Poster design review" to "Studio 3", invite.title to invite.place)
            assertEquals(LocalDateTime(2026, 10, 14, 14, 0), invite.time.start)
            assertEquals("Martin", invite.organizer)
            assertNull(invite.answer)
            assertFalse(invite.stored)
            assertEquals("work", invite.calendar.id)
            assertEquals(listOf("home", "work"), invite.calendars.map { it.id })
            assertEquals(listOf(false, true), invite.day?.map { it.busy })
        }

    @Test
    fun acceptingCreatesTheEventWithTheAnswerAndLetsTheServerSendIt() =
        runTest {
            val server = FakeCalendarServer(review())
            assertTrue(invites(server).save(source, "home", InviteAnswer.Accepted))
            val set = server.set()
            assertTrue(set.getValue("sendSchedulingMessages").jsonPrimitive.boolean)
            val event = set.path("create", "invite")
            assertEquals(setOf("home"), event.path("calendarIds").keys)
            assertEquals("accepted", event.path("participants", "me").getValue("participationStatus").text())
            assertEquals("accepted", event.path("participants", "martin").getValue("participationStatus").text())
            assertTrue("method" !in event && "id" !in event)
        }

    @Test
    fun answeringAStoredInviteChangesOnlyTheUsersOwnStatus() =
        runTest {
            val server = FakeCalendarServer(review(), review(id = "e1", calendar = "home"))
            assertEquals("home", find(server).calendar.id)
            assertTrue(invites(server).save(source, "home", InviteAnswer.Maybe))
            val patch = server.set().path("update", "e1")
            assertEquals(mapOf("participants/me/participationStatus" to JsonPrimitive("tentative")), patch.toMap())
        }

    @Test
    fun aMovedInviteSaysFromWhereAndAsksAgain() =
        runTest {
            val stored = review(id = "e1", calendar = "work", status = "accepted", more = """"alerts": {}, """)
            val server = FakeCalendarServer(review(start = "2026-10-15T14:00:00", sequence = 1, place = null), stored)
            val invite = find(server)
            assertEquals(LocalDateTime(2026, 10, 14, 14, 0), invite.movedFrom?.start)
            assertNull(invite.answer)
            assertTrue(invites(server).save(source, "work", InviteAnswer.Accepted))
            val patch = server.set().path("update", "e1")
            assertEquals("2026-10-15T14:00:00", patch.getValue("start").text())
            assertEquals(JsonNull, patch["locations"])
            assertTrue("alerts" !in patch && "uid" !in patch, "What the user set stays")
        }

    @Test
    fun anOldMailShowsTheEventAsItIsNow() =
        runTest {
            val now =
                review(id = "e1", calendar = "work", start = "2026-10-15T14:00:00", sequence = 1, status = "declined")
            val invite = find(FakeCalendarServer(review(), now))
            assertEquals(LocalDateTime(2026, 10, 15, 14, 0), invite.time.start)
            assertEquals(InviteAnswer.Declined, invite.answer)
            assertNull(invite.movedFrom)
        }

    @Test
    fun aCancelledInviteIsRemovedWithoutTellingAnyone() =
        runTest {
            val stored = review(id = "e1", calendar = "work", status = "accepted")
            val server = FakeCalendarServer(review(method = "cancel", sequence = 1), stored)
            assertEquals(InviteKind.Cancelled, find(server).kind)
            assertFalse(invites(server).save(source, "work", InviteAnswer.Accepted), "There is nothing to accept")
            assertTrue(invites(server).remove(source))
            assertEquals(
                listOf("e1"),
                server
                    .set()
                    .getValue("destroy")
                    .jsonArray
                    .map { it.text() },
            )
            assertTrue("sendSchedulingMessages" !in server.set())
        }

    @Test
    fun movingAStoredInviteKeepsItsAnswerAndTellsNobody() =
        runTest {
            val server = FakeCalendarServer(review(), review(id = "e1", calendar = "work", status = "accepted"))
            assertTrue(invites(server).move(source, "home"))
            assertEquals(setOf("calendarIds"), server.set().path("update", "e1").keys)
            assertTrue("sendSchedulingMessages" !in server.set())
        }

    @Test
    fun anEventFileIsKeptWithoutAnAnswer() =
        runTest {
            val server = FakeCalendarServer(event("concert", start = "2026-10-14T20:00:00", calendar = null))
            assertEquals(InviteKind.Event, find(server).kind)
            assertTrue(invites(server).save(source, "work", answer = null))
            assertFalse(
                server
                    .set()
                    .getValue("sendSchedulingMessages")
                    .jsonPrimitive.boolean,
            )
        }

    @Test
    fun aPastEventIsOverUnlessItRepeats() =
        runTest {
            val weekly = """"recurrenceRule": {"frequency": "weekly"}, """
            assertEquals(InviteKind.Over, find(FakeCalendarServer(review(start = PAST))).kind)
            assertEquals(InviteKind.Invitation, find(FakeCalendarServer(review(start = PAST, more = weekly))).kind)
            val listed = """"recurrenceOverrides": {"2026-12-01T10:00:00": {}}, """
            assertEquals(InviteKind.Invitation, find(FakeCalendarServer(review(start = PAST, more = listed))).kind)
        }

    @Test
    fun anEventElsewhereAlsoSaysItsOwnTime() =
        runTest {
            val invite = find(FakeCalendarServer(review(start = "2026-10-14T09:00:00", zone = "America/New_York")))
            assertEquals("America/New_York", invite.zone)
            assertEquals(LocalTime(15, 0), invite.time.start.time)
            assertEquals(EventClock("New York", LocalTime(9, 0), LocalTime(10, 30)), invite.elsewhere)
        }

    @Test
    fun aFileWithoutOneEventToAnswerShowsNoCard() =
        runTest {
            val several = review() + ", " + event("other", start = "2026-10-14T20:00:00")
            assertNull(invites(FakeCalendarServer(several)).find(source))
            assertNull(invites(FakeCalendarServer(review(method = "reply"))).find(source))
            assertNull(invites(FakeCalendarServer(review(organizer = "ada@example.org"))).find(source))
        }

    @Test
    fun aRefusedChangeSaysSo() =
        runTest {
            val server = FakeCalendarServer(review()).apply { refused = setOf("CalendarEvent/set") }
            assertFalse(invites(server).save(source, "work", InviteAnswer.Accepted))
        }

    @Test
    fun anInviteToOneDateOfASeriesAsksAboutThatDate() =
        runTest {
            val guest = """{"calendarAddress": "mailto:Ada@example.org", "participationStatus": "needs-action"}"""
            val more = """"recurrenceRule": {"frequency": "weekly"},
                "recurrenceOverrides": {"2026-10-21T14:00:00": {"participants/me": $guest}}, """
            val server = FakeCalendarServer(review(more = more, invited = false))
            val invite = find(server)
            assertEquals(InviteKind.Invitation, invite.kind)
            assertEquals(LocalDateTime(2026, 10, 21, 14, 0), invite.time.start)
            assertTrue(invites(server).save(source, "work", InviteAnswer.Accepted, seen = invite))
            assertTrue(
                server
                    .set()
                    .getValue("sendSchedulingMessages")
                    .jsonPrimitive.boolean,
            )
        }

    private fun JsonElement.text() = jsonPrimitive.content

    /** Martin's invitation of Ada to a review, as its file brings it, or as [id] in [calendar]. */
    private fun review(
        id: String? = null,
        calendar: String? = null,
        start: String = "2026-10-14T14:00:00",
        zone: String = "Europe/Zurich",
        sequence: Int = 0,
        status: String = "needs-action",
        method: String = "request",
        place: String? = "Studio 3",
        organizer: String = "martin@example.org",
        more: String = "",
        invited: Boolean = true,
    ): String {
        val me = """, "me": {"calendarAddress": "mailto:Ada@example.org", "participationStatus": "$status"}"""
        val identity = if (id == null) """"method": "$method", """ else """"id": "$id", """
        val calendars = if (calendar == null) "" else """"calendarIds": {"$calendar": true}, """
        val location = if (place == null) "" else """"locations": {"l": {"name": "$place"}}, """
        return """
            {"@type": "Event", "uid": "review", "title": "Poster design review", $identity $calendars $location $more
             "sequence": $sequence, "updated": "2026-10-10T08:00:0${sequence}Z",
             "start": "$start", "duration": "PT1H30M", "timeZone": "$zone",
             "organizerCalendarAddress": "mailto:$organizer",
             "participants": {
               "martin": {"name": "Martin", "calendarAddress": "mailto:$organizer",
                 "roles": {"owner": true}, "participationStatus": "accepted"}${if (invited) me else ""}}}
            """.trimIndent()
    }

    private fun event(
        uid: String,
        start: String,
        calendar: String? = "home",
        more: String = "",
    ): String {
        val calendars = if (calendar == null) "" else """"calendarIds": {"$calendar": true}, """
        return """{"id": "$uid", "uid": "$uid", $calendars $more "start": "$start", "duration": "PT1H"}"""
    }

    private companion object {
        const val PAST = "2026-10-01T14:00:00"
    }
}
