package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.RowEnd
import com.otusfoss.core.designsystem.mail.inbox.components.RowMark
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.conversationRow
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a row's date pill shows and says. */
class RowDatePillTest {
    private val day = LocalDate(2027, 3, 12)
    private val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots)
    private val mail =
        mailMessage("m1").copy(attributes = MailAttributes(unread = true, hasAttachment = true, invite = true))
    private val row = model(mail).text

    private fun model(message: MailMessage) = conversationRow(message, RowLook(), formatter, day, mixed = false)

    private fun pill(
        onTop: Boolean,
        date: LocalDate = day,
        time: LocalTime? = LocalTime(14, 30),
        kind: DateKind = DateKind.Event,
    ) = formatter.rowDatePill(
        DatedMail(MessageKey("acc", "m1"), MailDate(kind, date, time, source = DateSource.Booking)),
        onTop,
        day,
    )

    private fun dated(
        kind: DateKind,
        words: String,
    ) = row.withDate(
        RowDatePill(DatedMail(MessageKey("acc", "m1"), MailDate(kind, day, source = DateSource.Booking)), words),
    ) {}

    @Test
    fun thePillTakesThePlaceOfTheMark() {
        assertEquals(RowEnd.Mark(RowMark.Invite), row.end)
        assertEquals("12 Mar", (dated(DateKind.Event, "12 Mar").end as? RowEnd.QuickUse)?.action?.label)
    }

    @Test
    fun onlyAnEventsPillHasASymbol() {
        assertEquals(
            Res.drawable.symbol_event,
            (dated(DateKind.Event, "12 Mar").end as? RowEnd.QuickUse)?.action?.symbol,
        )
        assertNull((dated(DateKind.Due, "Due 12 Mar").end as? RowEnd.QuickUse)?.action?.symbol)
    }

    @Test
    fun screenReadersHearTheDateAfterEveryMark() {
        assertEquals("${row.description} Event 12 Mar.", dated(DateKind.Event, "12 Mar").description)
        assertEquals("${row.description} Due 12 Mar.", dated(DateKind.Due, "Due 12 Mar").description)
        assertTrue("Attachment" in row.description && "Invitation" in row.description)
    }

    @Test
    fun aRowOnTopSaysTheDayAndTheStartOfItsEvent() {
        val tomorrow = day.plus(1, DateTimeUnit.DAY)

        assertEquals("Today, 14:30", pill(onTop = true).words)
        assertEquals("Tmrw, 14:30", pill(onTop = true, date = tomorrow).words)
        assertEquals("Tomorrow, 14:30", pill(onTop = true, date = tomorrow).spoken)
        assertEquals("Today", pill(onTop = true, time = null).words)
        assertEquals("Tmrw", pill(onTop = true, date = tomorrow, time = null).words)
        assertTrue(pill(onTop = true).replacesArrival)
    }

    @Test
    fun otherPillsNameOnlyTheDayAndKeepTheArrival() {
        val tomorrow = day.plus(1, DateTimeUnit.DAY)
        val others =
            listOf(
                pill(onTop = false, date = tomorrow),
                pill(onTop = true, kind = DateKind.Due),
                pill(onTop = true, date = day.plus(2, DateTimeUnit.DAY)),
            )

        assertEquals(listOf("Tomorrow", "Due today", "14 Mar"), others.map { it.words })
        assertTrue(others.none { it.replacesArrival })
    }

    @Test
    fun onlyARowOnTopCanLeaveOutWhenItsMailCame() {
        val onTop = mail.copy(placedBy = RowPlacement(day.atTime(14, 30), upcoming = true, dated = true))
        val timed = model(onTop)
        val bare = timed.ticketText

        assertNull(model(mail).ticketText)
        assertEquals("", bare?.trailing)
        assertEquals(timed.text.description.replace("${timed.text.trailing}. ", ""), bare?.description)
    }
}
