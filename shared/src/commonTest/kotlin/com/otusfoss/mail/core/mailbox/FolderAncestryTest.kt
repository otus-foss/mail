package com.otusfoss.mail.core.mailbox

import kotlin.test.Test
import kotlin.test.assertEquals

class FolderAncestryTest {
    private fun folder(
        id: String,
        parentId: String? = null,
        role: MailboxRole? = null,
    ) = MailFolder("ada", id, id, parentId, role)

    private fun List<MailFolder>.keptIds() = outsideBins().map { it.id }

    @Test
    fun everythingBelowTrashAndSpamIsInABinHoweverDeep() {
        val folders =
            listOf(
                folder("older", parentId = "old"),
                folder("work"),
                folder("old", parentId = "trash"),
                folder("trash", role = MailboxRole.Trash),
                folder("spam", parentId = "work", role = MailboxRole.Junk),
                folder("kept", parentId = "spam"),
                folder("acme", parentId = "work"),
            )
        assertEquals(listOf("work", "acme"), folders.keptIds())
        val counting = folders.associate { it.id to FolderAncestry(folders).countingRole(it) }
        assertEquals(MailboxRole.Trash, counting["older"])
        assertEquals(MailboxRole.Junk, counting["kept"])
        assertEquals(null, counting["acme"])
    }

    @Test
    fun theNearestBinDecidesWhatAFolderCountsAs() {
        val trash = folder("trash", role = MailboxRole.Trash)
        val spam = folder("spam", parentId = "trash", role = MailboxRole.Junk)
        val kept = folder("kept", parentId = "spam")
        assertEquals(MailboxRole.Junk, FolderAncestry(listOf(kept, spam, trash)).countingRole(kept))
    }

    @Test
    fun missingParentsAndCyclesEndTheWalk() {
        val folders =
            listOf(
                folder("orphan", parentId = "gone"),
                folder("x", parentId = "y"),
                folder("y", parentId = "x"),
                folder("self", parentId = "self"),
                folder("hung", parentId = "x"),
            )
        assertEquals(listOf("orphan", "x", "y", "self", "hung"), folders.keptIds())
        val ancestry = FolderAncestry(folders)
        assertEquals(listOf("x", "y"), ancestry.above(folders.last()).map { it.id })
        assertEquals(emptyList(), ancestry.above(folders[3]))
    }
}
