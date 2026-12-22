package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.data.ThreadView
import com.otusfoss.mail.core.messages.data.inConversation
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class ShownDateTest {
    private val folders =
        mapOf(
            "inbox" to MessageFolder("inbox", listOf("Inbox"), MailboxRole.Inbox),
            "archive" to MessageFolder("archive", listOf("Archive"), MailboxRole.Archive),
        )

    private fun email(
        id: String,
        day: Int,
        box: String,
    ) = EmailObject(
        id = id,
        threadId = "t1",
        mailboxIds = mapOf(box to true),
        receivedAt = "2027-03-0${day}T09:30:00Z",
    )

    @Test
    fun theStripNamesAnArchivedMailsDateBeforeThePagesLoad() {
        val reply = email("reply", 2, "inbox")
        val ticket = email("ticket", 1, "archive")
        val row =
            reply
                .toMessage(MailLocation("inbox", "Ada", "ada", mailboxId = "inbox"), TimeZone.UTC)
                .inConversation(
                    reply,
                    listOf(reply, ticket),
                    "inbox",
                    ThreadView(setOf("inbox"), emptySet()),
                    TimeZone.UTC,
                )
        val dates = MailDates().apply { add("ada", mapOf("ticket" to record(1, leg(12)))) }
        val today = LocalDate(2027, 3, 5)
        val source = ReadStripSource(row, folders, emptySet(), today, null, CodeEnds(), DateReminder(null, null))

        val shown = ReadState(row).countingDate(source, dates)

        assertEquals(MessageKey("ada", "ticket"), shown?.mail)
        assertEquals(LocalDate(2027, 3, 12), shown?.date?.day)
    }
}
