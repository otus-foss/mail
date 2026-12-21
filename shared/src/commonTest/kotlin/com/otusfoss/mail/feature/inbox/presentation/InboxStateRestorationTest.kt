package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailboxScope
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class InboxStateRestorationTest {
    @Test
    fun restoringSearchKeepsTheAccountMailboxAndFolderPillIdentities() {
        val search =
            InboxSearch(
                query = "saved query",
                accounts = setOf("ada"),
                mailboxes = setOf(MailboxScope("ada", "Receipts")),
            )
        val pill = InboxPill.Folder("ada", "r")
        val state = InboxState(true, search, folderPill = pill)
        val restored = assertNotNull(InboxState.saver().roundTrip(state))
        assertEquals(search, restored.search)
        assertEquals(pill, restored.folderPill)
        assertEquals(emptySet(), restored.matching.mailboxes)
        restored.closeSearch()
        assertFalse(restored.searching)
        assertEquals(InboxSearch(), restored.search)
        assertEquals(pill, restored.folderPill)
    }

    @Test
    fun aFolderPageRestoresItsOwnDefaultInsteadOfTheInbox() {
        val default = InboxSearch(mailboxes = setOf(MailboxScope("ada", "Receipts")))
        val state = InboxState(true, default.copy(query = "invoices"), default)
        val restored = assertNotNull(InboxState.saver(default).roundTrip(state))
        restored.reset()
        assertEquals(default, restored.matching)
    }
}
