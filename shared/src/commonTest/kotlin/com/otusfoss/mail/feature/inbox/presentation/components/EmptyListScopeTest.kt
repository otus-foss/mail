package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Choosing another pill starts an empty list's page count again, even when the search stays the same. */
class EmptyListScopeTest {
    @Test
    fun anotherFolderPillIsANewScope() {
        assertNotEquals(
            emptyListScope(InboxState(folderPill = InboxPill.Folder("ada", "a")), listed()),
            emptyListScope(InboxState(folderPill = InboxPill.Folder("ada", "b")), listed()),
        )
    }

    @Test
    fun theSamePillKeepsItsScope() {
        assertEquals(emptyListScope(InboxState(), listed()), emptyListScope(InboxState(), listed()))
    }

    private fun listed() = ListedMail(emptyList(), InboxFilters())
}
