package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The open message's bar and menu, against a server that answers like Stalwart. */
@RunWith(RobolectricTestRunner::class)
class MessageActionsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    private fun openMessage(behavior: MailBehavior = MailBehavior()) {
        compose.show {
            App(services = server.services(), behaviorState = MailBehaviorState(initial = behavior))
        }
        compose.waitForText("Welcome")
        compose.onNodeWithText("Welcome").performClick()
        // Folder actions appear once folders and rules have loaded.
        compose.waitForCall(server, "SieveScript/get")
        compose.waitForIdle()
    }

    private fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    /** Opens the page's menu, checks it offers [label], and closes it again. */
    private fun menuOffers(label: String): Boolean {
        compose.onNodeWithContentDescription("More actions").performClick()
        val offered = compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        Espresso.pressBack()
        compose.waitForIdle()
        return offered
    }

    private fun chooseFromMenu(label: String) {
        compose.onNodeWithContentDescription("More actions").performClick()
        // Background syncs can reload the message, so its read state may settle a moment late.
        compose.waitFor { compose.onAllNodesWithText(label).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText(label).performScrollTo().performClick()
    }

    private fun lastUpdate(): String {
        compose.waitForCall(server, "Email/set")
        return server.calls.last { "Email/set" in it }
    }

    @Test
    fun openingAMessageMarksItReadAndMarksChangeOnTheServer() {
        openMessage()
        val read = lastUpdate()
        assertTrue(read, "\"update\":{\"m1\":{\"keywords/\$seen\":true}}" in read)

        chooseFromMenu("Mark unread")
        assertTrue(menuOffers("Mark read"))
        compose.waitFor { server.calls.count { "Email/set" in it } == 2 }
        val unread = lastUpdate()
        assertTrue(unread, "\"update\":{\"m1\":{\"keywords/\$seen\":null}}" in unread)

        chooseFromMenu("Flag")
        assertTrue(menuOffers("Unflag"))
        compose.waitFor { server.calls.count { "Email/set" in it } == 3 }
        val flag = lastUpdate()
        assertTrue(flag, "\"update\":{\"m1\":{\"keywords/\$flagged\":true}}" in flag)
    }

    @Test
    fun aMessageStaysUnreadWhenOpeningIsSetNotToMarkIt() {
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        assertTrue(menuOffers("Mark read"))
        assertEquals(0, server.calls.count { "Email/set" in it })
    }

    @Test
    fun archiveFilesTheMessageIntoTheArchiveFolderAndTheRowStaysOut() {
        server.folders += """{"id": "x", "name": "Old mail", "role": "archive"}"""
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        chooseFromMenu("Archive")
        val archive = lastUpdate()
        assertTrue(archive, "\"update\":{\"m1\":{\"mailboxIds/a\":null,\"mailboxIds/x\":true}}" in archive)
        compose.onNodeWithContentDescription("More actions").assertDoesNotExist()

        // A successful move refreshes the folders but not the list, which this server would refill.
        val afterArchive = server.calls.indexOfFirst { "Email/set" in it }
        compose.waitFor { server.calls.drop(afterArchive).any { "Mailbox/get" in it } }
        compose.waitForIdle()
        // Reading ahead for dates queries too, by when mail arrived, which no list does.
        assertTrue(server.calls.drop(afterArchive).none { "Email/query" in it && "\"after\"" !in it })
        compose.onNodeWithText("Welcome").assertDoesNotExist()
    }

    @Test
    fun trashFilesTheMessageIntoTheTrashFolder() {
        server.folders += """{"id": "t", "name": "Deleted", "role": "trash"}"""
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        button("Delete").performClick()
        val trash = lastUpdate()
        assertTrue(trash, "\"update\":{\"m1\":{\"mailboxIds/a\":null,\"mailboxIds/t\":true}}" in trash)
    }

    @Test
    fun readLaterSavesTheMessageInPlaceAndCanRemoveIt() {
        server.folders += """{"id": "l", "name": "Read later"}"""
        openMessage(MailBehavior(readLater = true, read = ReadBehavior(markReadOnOpen = false)))
        button("Read later").performClick()
        val save = lastUpdate()
        assertTrue(save, "\"update\":{\"m1\":{\"mailboxIds/l\":true}}" in save)

        // The message stays open and in the inbox, now offering to leave Read later.
        button("Remove from Read later").performClick()
        compose.waitFor { server.calls.count { "Email/set" in it } == 2 }
        val remove = lastUpdate()
        assertTrue(remove, "\"update\":{\"m1\":{\"mailboxIds/l\":null}}" in remove)
    }

    @Test
    fun trashTakesTheMessageOutOfEveryFolder() {
        server.folders += """{"id": "t", "name": "Deleted", "role": "trash"}"""
        server.folders += """{"id": "l", "name": "Read later"}"""
        server.alsoIn += "l"
        openMessage(MailBehavior(readLater = true, read = ReadBehavior(markReadOnOpen = false)))
        button("Delete").performClick()
        val trash = lastUpdate()
        val patch = "\"update\":{\"m1\":{\"mailboxIds/a\":null,\"mailboxIds/l\":null,\"mailboxIds/t\":true}}"
        assertTrue(trash, patch in trash)
    }

    @Test
    fun actionsWithoutAFolderRoleOrPermissionAreNotOffered() {
        server.folders[0] =
            """{"id": "a", "name": "Inbox", "role": "inbox", "myRights": {"maySetKeywords": false}}"""
        // Read later is off, so its folder is an ordinary one.
        server.folders += """{"id": "l", "name": "Read later"}"""
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        // Unavailable actions keep their slots, disabled, so the bar never shifts.
        button("Delete").assertIsNotEnabled()
        assertFalse(menuOffers("Archive"))
        assertFalse(menuOffers("Flag"))
        assertTrue(menuOffers("Mark read"))
        button("Read later").assertDoesNotExist()
    }

    @Test
    fun aRefusedMarkIsUndoneAndReported() {
        server.refuseUpdates = true
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("Flag").performScrollTo()
        // The toast closes on its timer, which an idle wait would run out.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Flag").performClick()
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            compose
                .onAllNodesWithText(
                    "Couldn't change the message",
                    substring = true,
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.mainClock.autoAdvance = true
        assertTrue(menuOffers("Flag"))
        assertFalse(menuOffers("Unflag"))
    }

    @Test
    fun moveFilesTheMessageIntoTheChosenFolderAndClosesIt() {
        server.folders += """{"id": "p", "name": "Projects"}"""
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        button("Move").performClick()
        compose.onNodeWithText("Projects").performClick()
        val move = lastUpdate()
        assertTrue(move, "\"update\":{\"m1\":{\"mailboxIds/a\":null,\"mailboxIds/p\":true}}" in move)
        compose.onNodeWithContentDescription("More actions").assertDoesNotExist()
    }

    @Test
    fun theFoldersSheetAddsTheConversationToATickedFolder() {
        server.alsoIn += "r"
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        compose.onNodeWithContentDescription("Show details", substring = true).performClick()
        compose.onAllNodes(hasText("Receipts", substring = true) and hasClickAction()).onFirst().performClick()
        // The sheet is over the panel, which offers the folder too.
        compose.onAllNodes(hasText("Amazon") and hasClickAction()).onLast().performClick()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        val add = lastUpdate()
        // The whole conversation goes in one call, each email adding only the ticked folder.
        assertTrue(add, "\"update\":{\"m1\":{\"mailboxIds/z\":true}}" in add)
    }

    @Test
    fun backClosesTheMessage() {
        openMessage(MailBehavior(read = ReadBehavior(markReadOnOpen = false)))
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("More actions").assertDoesNotExist()
        compose.onNodeWithText("Welcome").assertIsDisplayed()
    }
}
