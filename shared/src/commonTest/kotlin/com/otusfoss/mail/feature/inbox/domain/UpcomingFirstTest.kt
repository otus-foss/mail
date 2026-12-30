package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.feature.inbox.presentation.feedMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class UpcomingFirstTest {
    private fun due(
        id: String,
        day: Int,
        arrived: Int,
    ): MailMessage =
        feedMessage(id).copy(
            received = ReceivedAt("2026-12-$arrived", "12:00"),
            placedBy = RowPlacement(LocalDateTime(2027, 1, day, 0, 0), upcoming = true),
        )

    private fun List<MailMessage>.ids() = upcomingFirst().map { it.id }

    /** A delete the server refused puts its row at the end, or anywhere else. */
    @Test
    fun rowsOfOneDayStandAsTheyArrivedWhereverTheyComeBack() {
        val newer = due("newer", day = 10, arrived = 20)
        val older = due("older", day = 10, arrived = 15)
        val sooner = due("sooner", day = 9, arrived = 11)

        assertEquals(listOf("sooner", "newer", "older"), listOf(newer, older, sooner).ids())
        assertEquals(listOf("sooner", "newer", "older"), listOf(older, sooner, newer).ids())
    }

    @Test
    fun aWholeDayComesBeforeMidnightHoweverItArrived() {
        val allDay = MailDate(DateKind.Event, LocalDate(2027, 1, 10), source = DateSource.Booking)
        val midnight = allDay.copy(time = LocalTime(0, 0))
        val older = due("whole day", day = 10, arrived = 15).copy(placedBy = allDay.placement(dated = true))
        val newer = due("midnight", day = 10, arrived = 20).copy(placedBy = midnight.placement(dated = true))

        assertEquals(listOf("whole day", "midnight"), listOf(newer, older).ids())
    }
}
