package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Selecting inbox rows from a held row's preview, and the selection's bar. */
@RunWith(RobolectricTestRunner::class)
class MessageSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    private val selectionBar get() = compose.onNode(hasContentDescription(SHELL) and hasClickAction())

    /** Opens the inbox once folders and rules have loaded, then selects the one message from its preview. */
    private fun selectWelcome() {
        compose.showInbox(
            server,
            MailBehaviorState(initial = MailBehavior(read = ReadBehavior(markReadOnOpen = false))),
        )
        compose.startSelecting("Welcome")
    }

    private fun assertNothingSelected() {
        selectionBar.assertDoesNotExist()
        // Outside selection the row reports no selected state at all.
        compose.onNodeWithText("Welcome").assertIsDisplayed()
        compose.onNode(hasText("Welcome") and isSelected()).assertDoesNotExist()
    }

    @Test
    fun selectInThePreviewSelectsTheRowAndShowsTheSelectionBar() {
        selectWelcome()
        compose.onNode(hasText("Welcome") and isSelected()).assertIsDisplayed()
        selectionBar.assertIsDisplayed()
    }

    @Test
    fun trashFilesTheSelectionAndEndsIt() {
        server.folders += """{"id": "t", "name": "Deleted", "role": "trash"}"""
        selectWelcome()
        compose.onNode(hasContentDescription("Delete") and hasClickAction()).performClick()
        val trash = compose.callsWith(server, "Email/set").last()
        assertTrue(trash, "\"update\":{\"m1\":{\"mailboxIds/a\":null,\"mailboxIds/t\":true}}" in trash)
        selectionBar.assertDoesNotExist()
    }

    @Test
    fun systemBackClearsTheSelection() {
        selectWelcome()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertNothingSelected()
    }

    @Test
    fun aTapOnTheOnlySelectedRowClearsTheSelectionWithoutOpeningIt() {
        selectWelcome()
        compose.onNodeWithText("Welcome").performClick()
        assertNothingSelected()
    }

    private companion object {
        const val SHELL = "Move, 1 message"
    }
}
