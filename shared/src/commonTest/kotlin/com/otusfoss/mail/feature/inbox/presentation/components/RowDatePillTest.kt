package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.RowMark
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

/** Which of a row's marks stand beside its date pill. */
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

    private fun marks(kind: DateKind) =
        row
            .withDate(
                RowDatePill(
                    DatedMail(MessageKey("acc", "m1"), MailDate(kind, day, source = DateSource.Booking)),
                    "12 Mar",
                ),
            ) {}
            .marks

    @Test
    fun anInvitationsMarkGoesBesideAnEventsPillOnly() {
        assertEquals(listOf(RowMark.Attachment), marks(DateKind.Event))
        assertEquals(listOf(RowMark.Attachment, RowMark.Invite), marks(DateKind.Due))
    }
}
