package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailboxScope
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.SearchField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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

    @Test
    fun aViewsTextIsAskedWithoutSearching() {
        assertNull(InboxState().asked)
        val view = InboxState(defaultSearch = InboxSearch(query = " late  invoice ", field = SearchField.Subject))
        assertEquals(InboxSearch(query = "late invoice", field = SearchField.Subject), view.asked)
        view.startSearch()
        view.update(InboxSearch())
        assertEquals(InboxSearch(), view.asked)
        view.closeSearch()
        assertEquals("late invoice", view.asked?.query)
    }
}
