package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InboxFiltersNarrowingTest {
    private val unread = InboxFilters(status = ReadStatus.Unread)
    private val receipts = InboxFilters(folders = setOf(FolderRef("ada", "r")))
    private val awaiting = InboxFilters(quick = setOf(QuickFacet.AwaitingReply))

    @Test
    fun rowsOfThePagesOwnFoldersCanNarrow() {
        assertTrue(unread.canNarrow(InboxFilters()))
        assertTrue(receipts.canNarrow(unread))
        assertTrue(receipts.copy(status = ReadStatus.Unread).canNarrow(receipts))
    }

    @Test
    fun rowsOfFoldersTheNewFiltersLeaveOutCannot() {
        assertFalse(unread.canNarrow(receipts))
        assertFalse(unread.canNarrow(awaiting), "Awaiting reply also showed Sent mail")
    }

    @Test
    fun anotherOrderCannot() {
        assertFalse(unread.copy(sort = FilterSort.OldestFirst).canNarrow(InboxFilters()))
    }
}
