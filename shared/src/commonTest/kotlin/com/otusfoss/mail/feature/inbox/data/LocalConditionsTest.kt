package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class LocalConditionsTest {
    private val now = Instant.parse("2026-10-27T12:00:00Z")

    private fun check(filters: InboxFilters) = localCheck(MailQuery(filters = filters), "ada", now, TimeZone.UTC)

    private fun row(
        attributes: MailAttributes = MailAttributes(),
        to: String = "ada@example.org",
        hoursAgo: Int = 1,
        fromList: Boolean = false,
    ) = ListedRow(
        MailMessage(
            id = "m",
            sender = MailSender("Grace", "grace@example.org"),
            subject = "Hi",
            body = "",
            received = ReceivedAt("2026-10-27", "11:00"),
            location = MailLocation("Inbox", "ada", mailboxRole = MailboxRole.Inbox),
            attributes = attributes,
            to = listOf(MailSender("Ada", to)),
        ),
        now - hoursAgo.hours,
        fromList,
    )

    @Test
    fun aRowPassesWhenItsMarksMeetEveryChoice() {
        val unreadFlagged =
            requireNotNull(check(InboxFilters(status = ReadStatus.Unread, quick = setOf(QuickFacet.Flagged))))
        assertTrue(unreadFlagged(row(MailAttributes(unread = true, flagged = true))))
        assertFalse(unreadFlagged(row(MailAttributes(unread = true))))
        assertFalse(unreadFlagged(row(MailAttributes(flagged = true))))
    }

    @Test
    fun recipientsAndDatesAreCheckedOnTheDevice() {
        val toAda = requireNotNull(check(InboxFilters(to = setOf("Ada@example.org"))))
        assertTrue(toAda(row()))
        assertFalse(toAda(row(to = "bob@example.org")))
        val today = requireNotNull(check(InboxFilters(date = DateFilter.Today)))
        assertEquals(listOf(true, false), listOf(1, 20).map { today(row(hoursAgo = it)) })
    }

    @Test
    fun newslettersAreTheRowsWithListHeaders() {
        val newsletters = requireNotNull(check(InboxFilters(types = setOf(TypeFacet.Newsletters))))
        assertTrue(newsletters(row(fromList = true)))
        assertFalse(newsletters(row()))
    }

    @Test
    fun whatTheDeviceDoesNotKeepWaitsForTheServer() {
        assertNull(check(InboxFilters(size = SizeFilter.Over1Mb)))
        assertNull(check(InboxFilters(quick = setOf(QuickFacet.AwaitingReply))))
        assertNull(check(InboxFilters(to = setOf("ada@example.org"), receivedIn = setOf(RecipientField.Bcc))))
    }
}
