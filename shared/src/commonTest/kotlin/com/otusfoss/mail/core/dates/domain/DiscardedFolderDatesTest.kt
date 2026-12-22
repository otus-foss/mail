package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.messageFoldersById
import com.otusfoss.mail.feature.read.presentation.messageFolders
import kotlin.test.Test
import kotlin.test.assertEquals

/** A folder below Trash or Spam holds discarded mail, whose dates count for no list and no strip. */
class DiscardedFolderDatesTest {
    private val folders =
        listOf(
            MailFolder("ada", "trash", "Trash", role = MailboxRole.Trash),
            MailFolder("ada", "old", "Old", parentId = "trash"),
            MailFolder("ada", "older", "Older", parentId = "old"),
            MailFolder("ada", "spam", "Spam", role = MailboxRole.Junk),
            MailFolder("ada", "kept", "Kept", parentId = "spam"),
            MailFolder("ada", "work", "Work"),
        )

    private fun counting(folders: Map<String, MessageFolder>) =
        listOf("old", "older", "kept", "work").filter { countsForDates(setOf(it), folders) }

    @Test
    fun aFolderBelowTrashOrSpamCountsAsThat() {
        val byId = folders.messageFoldersById()

        assertEquals(listOf("work"), counting(byId))
        assertEquals(false, countsForDates(setOf("work", "kept"), byId), "Below Spam is Spam")
        assertEquals(true, countsForDates(setOf("work", "old"), byId), "Also in a folder that counts")
    }

    @Test
    fun theStripsFoldersFollowTheSameRuleAndKeepTheirNames() {
        val shown = AccountFolders("ada", "Ada", folders).messageFolders { null }.associateBy { it.id }

        assertEquals(listOf("work"), counting(shown))
        assertEquals(null, shown.getValue("old").role)
        assertEquals(listOf("Trash", "Old"), shown.getValue("old").path)
    }
}
