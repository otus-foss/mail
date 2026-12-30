package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.domain.orderedFolders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadFoldersTest {
    private val inbox = MessageFolder("in", listOf("Inbox"), role = MailboxRole.Inbox)
    private val readLater = MessageFolder("rl", listOf("Read later"), readLater = true)
    private val financeInvoices = MessageFolder("fi", listOf("Finance", "Invoices"), color = "yellow")
    private val freelancingInvoices = MessageFolder("fri", listOf("freelancing", "Invoices"), color = "pink")
    private val archive = MessageFolder("ar", listOf("Archive 2025"), color = "green")
    private val junk = MessageFolder("sp", listOf("Junk"), role = MailboxRole.Junk)
    private val all =
        listOf(inbox, readLater, financeInvoices, freelancingInvoices, archive, junk).associateBy { it.id }

    @Test
    fun putsTheInboxFirstThenSortsByPath() =
        assertEquals(
            listOf(inbox, archive, financeInvoices, freelancingInvoices, readLater),
            orderedFolders(setOf("rl", "fri", "ar", "in", "fi"), all),
        )

    @Test
    fun leavesOutFoldersNobodyKnows() = assertEquals(listOf(archive), orderedFolders(setOf("gone", "ar"), all))

    @Test
    fun onlyTheSpamFolderIsJunk() {
        assertTrue(inJunk(setOf("sp", "in"), all))
        assertFalse(inJunk(setOf("in", "gone"), all))
    }
}
