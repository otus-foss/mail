package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.espresso.Espresso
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

/** Holding a row in the app, whose saved behavior marks opened mail read. */
@RunWith(RobolectricTestRunner::class)
class MailPreviewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    private val preview get() = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Preview"))

    private fun openPreview() {
        server.folders += """{"id": "t", "name": "Deleted", "role": "trash"}"""
        compose.showInbox(
            server,
            MailBehaviorState(initial = MailBehavior(read = ReadBehavior(markReadOnOpen = true))),
        )
        compose.hold("Welcome")
        preview.assertExists()
    }

    private fun assertClosed() {
        compose.waitForIdle()
        preview.assertDoesNotExist()
    }

    private fun sentChanges() = server.calls.filter { "Email/set" in it }

    @Test
    fun aPreviewLeavesTheMailUnread() {
        openPreview()
        compose.waitForText("Couldn't load the full message.")
        compose.onNodeWithText("Mark read").assertIsDisplayed()
        Espresso.pressBack()
        assertClosed()
        assertEquals(emptyList<String>(), sentChanges())
        compose.hold("Welcome")
        compose.onNodeWithText("Mark read").assertIsDisplayed()
    }

    @Test
    fun aTapOnTheCardOpensTheMailAndMarksItRead() {
        openPreview()
        compose.onNode(hasText("Grace Hopper") and hasAnyAncestor(isDialog())).performClick()
        assertClosed()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
        compose.waitForCall(server, "Email/set", "\$seen")
    }

    @Test
    fun markReadFromTheMenuKeepsTheMailInTheList() {
        openPreview()
        compose.previewAction("Mark read")
        assertClosed()
        compose.waitForCall(server, "Email/set", "\$seen")
        compose.onNodeWithText("Welcome").assertIsDisplayed()
    }

    @Test
    fun deleteFilesTheMailAndClosesThePreview() {
        openPreview()
        compose.previewAction("Delete")
        assertClosed()
        val trash = compose.callsWith(server, "Email/set").last()
        assertTrue(trash, "\"mailboxIds/t\":true" in trash)
        compose.onNodeWithText("Welcome").assertDoesNotExist()
    }

    @Test
    fun moveOpensTheFolders() {
        openPreview()
        compose.previewAction("Move")
        assertClosed()
        compose.waitForText("Move to")
    }

    @Test
    fun screenReadersHearWhatAHoldDoesAndCanSelect() {
        openPreview()
        Espresso.pressBack()
        assertClosed()
        val row = compose.onNodeWithText("Welcome")
        val config = row.fetchSemanticsNode().config
        assertEquals("Preview", config[SemanticsActions.OnLongClick].label)
        val select = config[SemanticsActions.CustomActions].single { it.label == "Select" }
        compose.runOnUiThread { select.action() }
        compose.onNode(hasText("Welcome") and isSelected()).assertIsDisplayed()
        val selecting = row.fetchSemanticsNode().config
        assertFalse(SemanticsActions.CustomActions in selecting)
        row.performSemanticsAction(SemanticsActions.OnLongClick)
        preview.assertDoesNotExist()
        compose.onNode(hasText("Welcome") and isSelected()).assertDoesNotExist()
    }
}
