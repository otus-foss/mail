package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.mail.core.dates.data.JmapDateCalendar
import com.otusfoss.mail.core.dates.data.fileDates
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.span
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeCalendarServer
import com.otusfoss.mail.testing.fileEvent
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

private val ZURICH = TimeZone.of("Europe/Zurich")

/** The invite card of a mail and its date sheet speak of one event in the calendar. */
class FileEventSharingTest {
    private val file = fileEvent()
    private val server = FakeCalendarServer(file)
    private val source = InviteFile(mailMessage("m1"), MailAttachment("ticket.ics", "text/calendar", 900, "ics"))
    private val invites = JmapInvites(server.connections, { Instant.parse("2027-01-05T08:00:00Z") }, { ZURICH })
    private val calendar = JmapDateCalendar(server.connections) { ZURICH }

    private val date =
        fileDates(listOf(CalendarEvent(Json.parseToJsonElement(file).jsonObject)), LocalDate(2027, 1, 4), ZURICH)
            .dates
            .single()
    private val asked = CalendarDate(MessageKey(ADA_LOGIN.id, "m1"), date, sender = "example.ch")

    private suspend fun looked() = assertIs<DateLookup.Writable>(calendar.find(asked))

    @Test
    fun aFileToKeepIsAnEventToAddOnItsCard() =
        runTest {
            assertEquals(InviteKind.Event, checkNotNull(invites.find(source)).kind)
        }

    @Test
    fun whatTheCardSavesTheDateSheetFindsSaved() =
        runTest {
            assertEquals(EventState.Missing, looked().event)

            assertTrue(invites.save(source, "home", answer = null))

            val found = looked()
            assertEquals(EventState.AtDate to "t-1", found.event to found.uid)
            assertEquals("home", found.chosen.id)
        }

    @Test
    fun aTicketOfABookingFindsTheEventItsConfirmationAdded() =
        runTest {
            val booked = date.copy(uid = null, booking = "QX4TZ9|Nachtfalter", source = DateSource.Booking)
            val confirmation = CalendarDate(MessageKey(ADA_LOGIN.id, "m0"), booked, sender = "example.ch")
            val entry = CalendarEntry("Nachtfalter", booked.span(ZURICH), "work")
            checkNotNull(calendar.save(confirmation, entry))
            val ticket = asked.copy(date = booked.copy(uid = "t-1"))

            val card = checkNotNull(invites.find(source.copy(bookings = listOf(ticket))))

            assertEquals(true, card.stored)
        }

    @Test
    fun whatTheDateSheetSavesTheCardFindsSaved() =
        runTest {
            val entry = CalendarEntry("Nachtfalter", date.span(ZURICH), "work")

            assertEquals("t-1", calendar.save(asked, entry)?.uid)

            val card = checkNotNull(invites.find(source))
            assertEquals(true to "work", card.stored to card.calendar.id)
            assertEquals(
                "t-1",
                server.events
                    .single()
                    .getValue("uid")
                    .jsonPrimitive.content,
            )
        }
}
