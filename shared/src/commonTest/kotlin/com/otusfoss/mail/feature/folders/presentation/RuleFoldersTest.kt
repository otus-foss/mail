package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.presentation.ownFolders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The folders a rule can file into, and the names of every folder a rule already uses. */
class RuleFoldersTest {
    private val folders =
        AccountFolders(
            "ada",
            "Ada",
            listOf(
                MailFolder("ada", "t", "Bin", role = MailboxRole.Trash),
                MailFolder("ada", "s", "Sent Messages", role = MailboxRole.Sent),
                MailFolder("ada", "d", "Drafts", role = MailboxRole.Drafts),
                MailFolder("ada", "l", "Later"),
                MailFolder("ada", "c", "Clients"),
                MailFolder("ada", "a", "Acme", parentId = "c"),
                MailFolder("ada", "i", "INBOX", role = MailboxRole.Inbox),
            ),
            readLaterId = "l",
        ).ruleFolders { null }

    @Test
    fun draftsAndSentAreNotOfferedButKeepTheirNames() {
        assertEquals(listOf("Inbox", "Read later", "Trash"), folders.system.map(folders::nameOf))
        assertEquals(listOf("Clients", "Acme"), folders.all.ownFolders().map { it.name })
        assertEquals(listOf("Drafts", "Sent"), listOf("d", "s").map(folders::name))
    }

    @Test
    fun aNestedFolderIsNamedByItsPathAndAMissingOneHasNoName() {
        assertEquals("Clients / Acme", folders.name("a"))
        assertNull(folders.name("gone"))
    }
}
