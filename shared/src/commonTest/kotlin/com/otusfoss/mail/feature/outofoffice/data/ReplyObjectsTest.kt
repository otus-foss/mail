package com.otusfoss.mail.feature.outofoffice.data

import com.otusfoss.mail.core.mail.VacationResponseObject
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

class ReplyObjectsTest {
    private val zone = TimeZone.of("Europe/Zurich")
    private val away =
        OutOfOfficeReply(
            enabled = true,
            firstDay = LocalDate(2026, 10, 24),
            lastDay = LocalDate(2026, 10, 25),
            message = "I'm away",
        )

    @Test
    fun daysRunFromTheirStartToTheStartOfTheDayAfterTheLast() {
        // Summer time ends on October 25, so the two midnights have different offsets.
        assertEquals(
            """{"isEnabled":true,"fromDate":"2026-10-23T22:00:00Z","toDate":"2026-10-25T23:00:00Z",""" +
                """"textBody":"I'm away","htmlBody":null}""",
            away.patch(OutOfOfficeReply(), zone).toString(),
        )
    }

    @Test
    fun theDaysReadBackAsTheyWerePicked() {
        val stored = VacationResponseObject(true, "2026-10-23T22:00:00Z", "2026-10-25T23:00:00Z", "I'm away")
        val moments = away.copy(startsAt = Instant.parse(stored.fromDate!!), endsAt = Instant.parse(stored.toDate!!))
        assertEquals(moments, stored.toReply(zone))
    }

    @Test
    fun anEndDuringADayCountsThatDay() {
        val stored = VacationResponseObject(toDate = "2026-10-25T12:00:00Z")
        assertEquals(LocalDate(2026, 10, 25), stored.toReply(zone).lastDay)
    }

    @Test
    fun anEndThatPassedDuringTheDayCountsAsOffAndTurningOnDropsIt() {
        // Another zone's midnight, which falls in the afternoon of the last day here.
        val west = TimeZone.of("America/Los_Angeles")
        val reply = VacationResponseObject(true, toDate = "2026-12-25T23:00:00Z", textBody = "Away").toReply(west)
        val later = Instant.parse("2026-12-26T03:00:00Z")
        val today = LocalDate(2026, 12, 25)

        assertFalse(reply.isOn(today, later))
        assertEquals(
            """{"toDate":null}""",
            reply.turned(on = true, today, later).patch(reply, west).toString(),
        )
    }

    @Test
    fun aStartLaterTodayHasNotBegun() {
        val reply = VacationResponseObject(true, fromDate = "2026-12-25T18:00:00Z").toReply(zone)

        assertFalse(reply.isSending(LocalDate(2026, 12, 25), Instant.parse("2026-12-25T09:00:00Z")))
    }

    @Test
    fun onlyChangedPropertiesAreSent() {
        assertEquals("""{"isEnabled":false}""", away.copy(enabled = false).patch(away, zone).toString())
        val open = away.copy(firstDay = null, lastDay = null)
        assertEquals("""{"fromDate":null,"toDate":null}""", open.patch(away, zone).toString())
    }

    @Test
    fun aReplyWithOnlyHtmlShowsItsText() {
        val html = "<p>I'm away</p><p>Alex</p>"
        assertEquals("I'm away\n\nAlex", VacationResponseObject(htmlBody = html).toReply(zone).message)
        assertEquals("I'm away\n\nAlex", VacationResponseObject(textBody = "", htmlBody = html).toReply(zone).message)
        assertEquals("Text", VacationResponseObject(textBody = "Text", htmlBody = html).toReply(zone).message)
    }
}
