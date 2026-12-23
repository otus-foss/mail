package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.ShownFolders
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the history and delivery lines say. */
class ReadLineTextTest {
    private val invoices = MessageFolder("i", listOf("Finance", "Invoices"))
    private val travel = MessageFolder("t", listOf("Travel"))

    private fun folders(
        vararg folders: MessageFolder,
        also: Boolean = true,
    ) = ShownFolders(also, folders.toList())

    @Test
    fun theHistoryNamesOneOtherFolderAndCountsMore() {
        assertEquals("also in Invoices", historyDetail(folders(invoices), newest = true))
        assertEquals("in Invoices", historyDetail(folders(invoices, also = false), newest = false))
        assertEquals("also in 2 folders", historyDetail(folders(invoices, travel), newest = false))
    }

    @Test
    fun withoutOtherFoldersOnlyTheNewestMessageSaysSo() {
        assertEquals("Latest", historyDetail(folders(), newest = true))
        assertNull(historyDetail(folders(), newest = false))
    }

    @Test
    fun aFailedDeliveryNamesTheFirstPersonAndCountsTheRest() {
        val sent = mailMessage("m").copy(to = listOf(MailSender("Anna Berg", "anna@example.org")))
        val anna = FailedDelivery("Anna@example.org", reply = null)
        val other = FailedDelivery("bo@example.org", reply = null)
        assertEquals("Not delivered to Anna Berg", failedTitle(sent, listOf(anna)))
        assertEquals("Not delivered to bo@example.org and 1 other", failedTitle(sent, listOf(other, anna)))
        assertEquals("Not delivered to Anna Berg and 2 others", failedTitle(sent, listOf(anna, other, other)))
    }
}
