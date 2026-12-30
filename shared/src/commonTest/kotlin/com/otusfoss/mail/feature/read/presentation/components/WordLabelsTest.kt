package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.tracking.domain.ArrivalDay
import com.otusfoss.mail.core.tracking.domain.ArrivalEstimate
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.feature.read.domain.EventTime
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.presentation.InviteDates
import com.otusfoss.mail.feature.read.presentation.OpenPart
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the words of an invitation and a parcel say, from the longest form to the shortest. */
class WordLabelsTest {
    private val format = DateFormatter(DateFormatPreference.DayMonthYearDots)
    private val today = LocalDate(2026, 10, 19)
    private val part = OpenPart("a", OpenPart.Kind.Invite)
    private val calendar = CalendarChoice("home", "Home", color = null)
    private val invite =
        Invite(
            kind = InviteKind.Invitation,
            title = "Planning",
            place = null,
            time = EventTime(LocalDateTime(2026, 10, 21, 14, 0), LocalDateTime(2026, 10, 21, 15, 0)),
            movedFrom = null,
            elsewhere = null,
            repeat = null,
            organizer = "Ruby Stein",
            answer = null,
            stored = false,
            calendar = calendar,
            calendars = listOf(calendar),
            day = null,
        )
    private val window = ArrivalEstimate(arrival(20), start = LocalTime(9, 0), end = LocalTime(11, 30))

    @Test
    fun anInvitationSaysWhenItIsAndWhereTheAnswerStands() {
        assertEquals(
            listOf("21 Oct, 14:00 · Pending", "21 Oct · Pending", "Pending"),
            forms(invite),
        )
        assertEquals("21 Oct, 14:00 · Accepted", forms(invite.copy(answer = InviteAnswer.Accepted)).first())
        assertEquals("Declined", forms(invite.copy(answer = InviteAnswer.Declined)).last())
        assertEquals("Maybe", forms(invite.copy(answer = InviteAnswer.Maybe)).last())
    }

    @Test
    fun anEventWithNobodyToAnswerSaysOnlyWhenItIs() {
        listOf(InviteKind.Event, InviteKind.Cancelled, InviteKind.Over).forEach { kind ->
            assertEquals(listOf("21 Oct, 14:00", "21 Oct"), forms(invite.copy(kind = kind)))
        }
        val spoken = word(invite.copy(kind = InviteKind.Cancelled)).spoken
        assertTrue(spoken.startsWith("Cancelled event, "), spoken)
    }

    @Test
    fun aWholeDayHasNoHourAndAnotherYearIsNamed() {
        val start = LocalDateTime(2027, 1, 6, 0, 0)
        val allDay = EventTime(start, LocalDateTime(2027, 1, 7, 0, 0), allDay = true)

        assertEquals(listOf("6 Jan 2027 · Pending", "Pending"), forms(invite.copy(time = allDay)))
    }

    @Test
    fun aParcelSaysWhenItShouldArrive() {
        assertEquals(listOf("Tmrw, 9:00–11:30", "Tmrw"), forms(shipment(window)))
        assertEquals(listOf("Today"), forms(shipment(ArrivalEstimate(arrival(19)))))
        assertEquals(listOf("23 Oct"), forms(shipment(ArrivalEstimate(arrival(23)))))
        assertEquals(listOf("20–22 Oct"), forms(shipment(ArrivalEstimate(arrival(20), lastDay = arrival(22)))))
        assertTrue(word(shipment(window)).spoken.startsWith("In transit, expected "))
    }

    @Test
    fun aParcelWithoutANewerEstimateSaysWhereItIs() {
        assertEquals(listOf("In transit"), forms(shipment(null)))
        assertEquals(listOf("In transit"), forms(shipment(ArrivalEstimate(arrival(18)))))
        assertEquals(listOf("Delivered"), forms(shipment(window, DeliveryStage.Delivered)))
    }

    private fun arrival(day: Int) = ArrivalDay(LocalDate(2026, 10, day))

    private fun shipment(
        arrival: ArrivalEstimate?,
        stage: DeliveryStage = DeliveryStage.InTransit,
    ) = Shipment(
        carrier = "Planzer",
        number = "12345.0012345678",
        url = "https://parcel.example.org",
        stage = stage,
        expectedArrival = arrival,
        groupingDomain = null,
    )

    private fun word(invite: Invite) = inviteWord("invite", invite, InviteDates(format, today), part) {}

    private fun word(shipment: Shipment) = parcelWord("parcel", shipment, format, today, part) {}

    private fun forms(invite: Invite) = word(invite).forms

    private fun forms(shipment: Shipment) = word(shipment).forms

    private val MailWord.forms: List<String> get() = listOf(label) + shorter
}
