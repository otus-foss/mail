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
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.conversationRow
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a row's date pill shows and says. */
class RowDatePillTest {
    private val day = LocalDate(2027, 3, 12)
    private val row =
        mailMessage("m1")
            .copy(attributes = MailAttributes(unread = true, hasAttachment = true, invite = true))
            .let {
                conversationRow(
                    it,
                    RowLook(),
                    DateFormatter(DateFormatPreference.DayMonthYearDots),
                    day,
                    mixed = false,
                ).text
            }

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
}
