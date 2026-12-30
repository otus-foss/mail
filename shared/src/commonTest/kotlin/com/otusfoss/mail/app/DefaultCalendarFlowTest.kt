package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.data.JmapDateCalendar
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.mailsettings.data.JmapDefaultCalendars
import com.otusfoss.mail.feature.read.data.JmapInvites
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeCalendarServer
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** A default calendar set in Settings is where invitations and dates in mail go next. */
class DefaultCalendarFlowTest {
    private val zone = TimeZone.of("Europe/Zurich")
    private val source = InviteFile(mailMessage("m1"), MailAttachment("invite.ics", "text/calendar", 900, "ics"))
    private val concert =
        CalendarDate(
            MessageKey(ADA_LOGIN.id, "m2"),
            MailDate(DateKind.Event, LocalDate(2027, 3, 12), LocalTime(20, 0), source = DateSource.Booking),
            sender = "example.org",
        )

    @Test
    fun theNewDefaultTakesTheNextInvitationAndDate() =
        runTest {
            val server = FakeCalendarServer(INVITATION)

            JmapDefaultCalendars(server.connections).set(ADA_LOGIN.id, "home")

            val invite = JmapInvites(server.connections, zone = { zone }).find(source)
            val date = assertIs<DateLookup.Writable>(JmapDateCalendar(server.connections) { zone }.find(concert))
            assertEquals("home", invite?.calendar?.id)
            assertEquals("home", date.chosen.id)
        }

    @Test
    fun anEventAlreadySavedStaysInItsCalendar() =
        runTest {
            val stored =
                """{"id": "e1", "uid": "review", "calendarIds": {"work": true},
                    "start": "2027-03-12T14:00:00", "duration": "PT1H", "timeZone": "Europe/Zurich"}"""
            val server = FakeCalendarServer(INVITATION, stored)

            JmapDefaultCalendars(server.connections).set(ADA_LOGIN.id, "home")

            assertEquals("work", JmapInvites(server.connections, zone = { zone }).find(source)?.calendar?.id)
            assertEquals(emptyList(), server.sets())
        }

    private companion object {
        const val INVITATION = """{"method": "request", "uid": "review", "title": "Poster design review",
            "start": "2027-03-12T14:00:00", "duration": "PT1H", "timeZone": "Europe/Zurich"}"""
    }
}
