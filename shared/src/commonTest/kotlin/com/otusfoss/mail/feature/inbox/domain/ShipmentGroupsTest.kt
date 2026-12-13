package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.memberMailboxes
import com.otusfoss.mail.core.messages.presentation.leaveEdit
import com.otusfoss.mail.core.messages.presentation.markEdit
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.components.openedRow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShipmentGroupsTest {
    private val shop =
        MailMessage(
            "a/old",
            MailSender("Shop", "shop@galaxus.ch", brandDomain = "galaxus.ch"),
            "Shipped",
            "Planzer tracking: 12345.0012345678.",
            ReceivedAt("2026-12-09", "11:00"),
            MailLocation(
                "Inbox",
                "Ada",
                "a",
                mailboxId = "in",
                mailboxIds = setOf("in"),
                mailboxRole = MailboxRole.Inbox,
            ),
            attributes = MailAttributes(unread = true),
            emailId = "old",
        )
    private val carrier =
        shop.copy(
            id = "a/new",
            emailId = "new",
            attributes = MailAttributes(flagged = true),
            sender = MailSender("Planzer", "info@planzergroup.com", brandDomain = "planzergroup.com"),
            subject = "Delivered",
            received = ReceivedAt("2026-12-10", "09:00"),
        )
    private val messages = listOf(shop, carrier)

    private fun List<MailMessage>.grouped() = groupShipments(associate { it.id to it.previewShipment() })

    private fun upsUpdate(
        id: String,
        domain: String,
    ) = shop.copy(
        id = "a/$id",
        emailId = id,
        sender = MailSender("UPS", "$id@$domain", brandDomain = domain),
        body = "UPS tracking: 1Z999AA10123456784.",
    )

    @Test
    fun onlyKnownSendersCanShareAParcelAcrossDomains() {
        val order = upsUpdate("order", "galaxus.ch")
        val delivery = upsUpdate("delivery", "notify.ups.com").copy(received = carrier.received)
        val other = upsUpdate("other", "ups.com.example").copy(received = ReceivedAt("2026-12-11", "10:00"))
        val rows = listOf(other, delivery, order).grouped()
        assertEquals("UPS", other.previewShipment()?.carrier)
        assertEquals(other, rows.first())
        assertEquals(listOf(delivery, order), rows.last().shipmentPages)
        assertEquals(setOf("delivery", "order"), rows.last().memberMailboxes.keys)
    }

    @Test
    fun otherVerifiedSendersGroupOnlyWithinTheSameDomainIgnoringCase() {
        val first = upsUpdate("first", "shop.example")
        val second = upsUpdate("second", "SHOP.EXAMPLE").copy(received = carrier.received)
        val subdomain = upsUpdate("third", "news.shop.example")
        val rows = listOf(second, first, subdomain).grouped()
        assertEquals(listOf(second, first), rows.first().shipmentPages)
        assertEquals(subdomain, rows.last())
    }

    @Test
    fun newestUpdateRepresentsBothAndEachPageKeepsItsOwnSender() {
        val row = messages.grouped().single()
        assertEquals(carrier.subject, row.subject)
        assertEquals(listOf(carrier, shop), row.shipmentPages)
        assertEquals(2, row.conversation?.messageCount)
        assertTrue(row.attributes.unread && row.attributes.flagged)
        assertEquals(setOf("old", "new"), row.memberMailboxes.keys)
        assertTrue(row.shipmentPages.all { it.conversation == null })
    }

    @Test
    fun notificationOrAlreadyOpenMessageDoesNotExpandToNewMatches() {
        val grouped = messages.grouped()
        assertEquals(carrier, grouped.openedRow(listOf(carrier.id)))
        assertEquals(shop, grouped.openedRow(listOf(shop.id)))
        assertEquals(grouped.single(), grouped.openedRow(grouped.single().sourceRowIds))
    }

    @Test
    fun otherAccountsOtherNumbersJunkAndUnverifiedMailStaySeparate() {
        val rest =
            listOf(
                shop.copy(id = "b/old", location = shop.location.copy(accountId = "b")),
                shop.copy(id = "a/diff", emailId = "diff", body = "Planzer tracking: 12345.0012345679."),
                shop.copy(
                    id = "a/spam",
                    emailId = "spam",
                    location = shop.location.copy(mailboxRole = MailboxRole.Junk),
                ),
                shop.copy(id = "a/fake", emailId = "fake", sender = shop.sender.copy(brandDomain = null)),
            )
        assertEquals(rest, (messages + rest).grouped().drop(1))
        assertFalse(messages.grouped().single().canGroupShipment())
    }

    @Test
    fun markAndArchiveUpdateBothRowsAndRollbackRestoresMixedReadState() =
        runTest {
            val source =
                object : MailSource {
                    override suspend fun messages(scope: MailScope) = InboxSnapshot(messages)
                }
            val feed = InboxFeedState(source, this)
            feed.refresh()
            yield()
            val row = feed.messages.grouped().single()
            val read = markEdit(row, MessageFlag.Read, true)
            feed.edits.shown(read)
            assertTrue(feed.messages.none { it.attributes.unread })
            feed.edits.settled(read, false)
            assertEquals(messages, feed.messages)
            val archive = leaveEdit(feed, row)
            assertEquals(setOf("old", "new"), archive.emailIds)
            feed.edits.shown(archive)
            assertTrue(feed.messages.isEmpty())
            feed.edits.settled(archive, false)
            assertEquals(messages.toSet(), feed.messages.toSet())
        }
}
