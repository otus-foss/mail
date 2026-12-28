package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.FolderRights
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.SharedMailboxes
import kotlin.test.Test
import kotlin.test.assertEquals

class SharedMailboxesTest {
    private val reviews =
        MailFolder("otus", "r", "Design reviews", rights = FolderRights(mayAddItems = false), sharedIn = "f1")
    private val shared = SharedMailboxes("f1", "florian@rubylabs.design", listOf(reviews))
    private val viewer = AccountFolders("otus", "otus@rubylabs.design", shared = listOf(shared))

    @Test
    fun aMailboxFromAConnectedOwnerShowsOnceUnderTheOwner() {
        val owner =
            AccountFolders(
                "florian",
                "Florian",
                listOf(MailFolder("florian", "r", "Design reviews")),
                mailboxAccountId = "f1",
            )
        val placement = sharedPlacements(listOf(viewer, owner)).single()
        assertEquals("florian", placement.accountId)
        assertEquals(null, placement.folder.sharedIn, "The owner's own folder is listed")
        assertEquals(
            SharedBy("florian@rubylabs.design", canEdit = false),
            placement.sharedBy,
            "Named as shared by its owner",
        )
    }

    @Test
    fun aMailboxFromAnUnknownOwnerShowsUnderTheLoginThatSeesIt() {
        val stranger = AccountFolders("x", "x@example.org", mailboxAccountId = "x1")
        val placement = sharedPlacements(listOf(viewer, stranger)).single()
        assertEquals("otus" to "florian@rubylabs.design", placement.accountId to placement.sharedBy.owner)
        assertEquals(reviews, placement.folder)
    }

    @Test
    fun aSameNamedAccountOnAnotherServerIsNotTheOwner() {
        val elsewhere =
            AccountFolders(
                "florian",
                "florian@rubylabs.design",
                listOf(MailFolder("florian", "r", "Receipts")),
                server = "https://elsewhere.example.org/jmap",
                mailboxAccountId = "f1",
            )
        assertEquals("otus", sharedPlacements(listOf(viewer, elsewhere)).single().accountId)
    }

    @Test
    fun anOwnerWithoutThatMailboxLeavesItUnderTheLogin() {
        val owner = AccountFolders("florian", "florian@rubylabs.design", mailboxAccountId = "f1")
        assertEquals("otus", sharedPlacements(listOf(viewer, owner)).single().accountId)
    }
}
