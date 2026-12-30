package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.SavedView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Saving the active filters as a view, and opening, narrowing, editing and deleting it. */
@RunWith(RobolectricTestRunner::class)
class SavedViewsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun savingTheActiveFiltersOpensTheViewAndPinsIt() {
        val scene = SavedViewScene(compose).apply { show() }
        scene.openFilters()
        compose.onNodeWithContentDescription("Save view").assertIsNotEnabled()
        compose.filterTab("Unread").performClick()
        compose.onNodeWithContentDescription("Save view").assertIsEnabled()
        scene.tap("Save view")
        compose.onNode(hasSetTextAction() and hasText("Unread")).performTextReplacement("Catch up")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Search Catch up").assertIsDisplayed()
        val view =
            scene.store
                .read()
                .values
                .single()
        assertEquals("Catch up" to InboxFilters(status = ReadStatus.Unread), view.name to view.filters)
        assertTrue(SidebarPin.View(view.id) in scene.layout.pinned)
        assertEquals(InboxPill.defaults(readLater = false), scene.behavior.behavior.list.pills)
    }

    @Test
    fun aNameIsNeeded() {
        val scene = SavedViewScene(compose).apply { show() }
        scene.openFilters()
        compose.filterTab("Unread").performClick()
        scene.tap("Save view")
        compose.onNode(hasSetTextAction() and hasText("Unread")).performTextReplacement(" ")
        compose.onNodeWithText("Enter a name.").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun narrowingTheViewsPageLeavesTheViewAlone() {
        val scene = SavedViewScene(compose, SavedViewScene.unread).apply { show() }
        scene.openFilters()
        compose.onNodeWithContentDescription("Save view").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Reset filters").assertIsNotEnabled()
        compose.onNodeWithText("Flagged").performClick()
        compose.onNodeWithContentDescription("Save view").assertIsEnabled()
        scene.tap("Reset filters")
        compose.filterTab("Unread").assertIsDisplayed()
        compose.onNodeWithContentDescription("Reset filters").assertIsNotEnabled()
        assertEquals(mapOf("unread" to SavedViewScene.unread), scene.store.read())
    }

    @Test
    fun savingTheEditorRenamesTheViewAndChangesItsFilters() {
        val scene = SavedViewScene(compose, SavedViewScene.unread)
        val pills = listOf(InboxPill.Filter.Unread, InboxPill.View(SavedViewScene.unread.id))
        scene.behavior.updateList { it.copy(pills = pills) }
        scene.show()
        scene.openEditor()
        scene.tap("Name, Unread receipts, opens page")
        compose.onNode(hasSetTextAction() and hasText("Unread receipts")).performTextReplacement("Receipts to read")
        compose.onNode(hasText("Save") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Attachments").performScrollTo().performClick()
        scene.tap("Save")
        compose.onNodeWithText("Search Receipts to read").assertIsDisplayed()
        compose.onNodeWithText("Receipts to read").assertIsDisplayed()
        assertEquals(pills, scene.behavior.behavior.list.pills)
        compose.onNodeWithContentDescription("Open filters, 2 active").assertIsDisplayed()
        assertEquals(
            "Receipts to read",
            scene.store
                .read()
                .getValue("unread")
                .name,
        )
    }

    @Test
    fun aViewNeedsOneFilter() {
        val scene = SavedViewScene(compose, SavedViewScene.unread).apply { show() }
        scene.openEditor()
        compose.onNodeWithContentDescription("Save").assertIsEnabled()
        compose.filterTab("All").performClick()
        compose.onNodeWithContentDescription("Save").assertIsNotEnabled()
    }

    @Test
    fun leavingTheEditorDropsItsChanges() {
        val scene = SavedViewScene(compose, SavedViewScene.unread).apply { show() }
        scene.openEditor()
        compose.filterTab("Read").performClick()
        scene.tap("Back")
        assertEquals(mapOf("unread" to SavedViewScene.unread), scene.store.read())
        compose.onNodeWithContentDescription("Open filters, 1 active").assertIsDisplayed()
    }

    /** No row holds the text, so only the server's answer can show the mail. */
    @Test
    fun aViewShowsMailOnlyTheServerFindsItsTextIn() {
        val filters = InboxFilters(status = ReadStatus.Unread)
        val scene = SavedViewScene(compose, SavedView("bills", "Bills", filters, query = "invoice")).apply { show() }
        compose.onNodeWithText("Welcome").assertIsDisplayed()
        compose.onNodeWithText("Search Bills").assertIsDisplayed()
        val searches = compose.callsWith(scene.server, "Email/query", """"text":"invoice"""")
        assertTrue(searches.toString(), searches.all { """"notKeyword":"${'$'}seen"""" in it })
    }

    @Test
    fun deletingTheOpenViewAsksFirstAndReturnsToTheInbox() {
        val twin = SavedView("twin", SavedViewScene.unread.name, query = "order")
        val scene = SavedViewScene(compose, SavedViewScene.unread, twin).apply { show() }
        scene.openEditor()
        scene.scrollEditorToEnd()
        compose.onNodeWithText("Delete view").performClick()
        compose.onNodeWithText("Delete Unread receipts?").assertIsDisplayed()
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForNode(hasText("Search mail"))
        assertEquals(mapOf("twin" to twin), scene.store.read())
        assertFalse(SidebarPin.View("unread") in scene.layout.pinned)
        assertEquals(SidebarPin.Inbox, scene.behavior.behavior.sidebar.startPage)
    }

    @Test
    fun aViewsPageComesBackNarrowedAfterTheProcessEnds() {
        val scene = SavedViewScene(compose, SavedViewScene.unread).apply { show() }
        scene.behavior.updateSidebar { it.copy(startPage = SidebarPin.Inbox) }
        scene.openFilters()
        compose.onNodeWithText("Newsletters").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Show mails").performClick()
        compose.waitForIdle()
        scene.restart()
        compose.onNodeWithText("Search Unread receipts").assertIsDisplayed()
        compose.onNodeWithContentDescription("Open filters, 2 active").assertIsDisplayed()
    }

    @Test
    fun aGoneFolderAndAccountShowAsMissingAndTheRestStillFilters() {
        val scene = SavedViewScene(compose, SavedViewScene.missing).apply { show() }
        compose.onNodeWithText("Welcome").assertIsDisplayed()
        scene.openEditor()
        compose.onNodeWithText("Missing folder", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Missing account", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun choosingAnotherFolderReplacesAMissingOne() {
        val filters = InboxFilters(folders = setOf(FolderRef("ada", "gone")))
        val scene = SavedViewScene(compose, SavedViewScene.unread.copy(filters = filters)).apply { show() }
        scene.openEditor()
        openFolderPicker("Missing folder")
        compose.onNode(hasText("Amazon") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Done").performClick()
        scene.tap("Save")
        assertEquals(setOf(FolderRef("ada", "z", includeSubfolders = false)), scene.savedFilters().folders)
    }

    @Test
    fun theEditorTakesOutTheSpamAViewIncludes() {
        val filters = SavedViewScene.unread.filters.copy(includedBins = setOf(MailboxRole.Junk))
        val scene = SavedViewScene(compose, SavedViewScene.unread.copy(filters = filters)).apply { show() }
        scene.openEditor()
        openFolderPicker("Any + Spam")
        compose.onNode(hasText("Spam") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Done").performClick()
        scene.tap("Save")
        assertEquals(SavedViewScene.unread.filters, scene.savedFilters())
    }

    private fun openFolderPicker(value: String) {
        compose.onNodeWithText(value, useUnmergedTree = true).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun SavedViewScene.savedFilters() = store.read().getValue("unread").filters
}
