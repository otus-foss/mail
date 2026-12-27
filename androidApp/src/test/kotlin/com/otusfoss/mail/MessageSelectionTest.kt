package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.inbox.domain.FoundMail
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Assert.assertEquals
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
        compose.back()
        assertNothingSelected()
    }

    @Test
    fun aTapOnTheOnlySelectedRowClearsTheSelectionWithoutOpeningIt() {
        selectWelcome()
        compose.onNodeWithText("Welcome").performClick()
        assertNothingSelected()
    }

    @Test
    fun rowsSelectedInSearchResultsKeepTheSelectionBar() {
        compose.show { PreviewInbox() }
        compose.openSearch()
        compose.searchField().performTextInput("october")
        compose.searchField().performImeAction()
        compose.waitForIdle()
        select(previewText.subject)
        selectionBar.assertIsDisplayed()
    }

    @Test
    fun aRowThatLeftTheListDoesNotComeBackSelected() {
        var messages by mutableStateOf(listOf(budget, invoice))
        compose.show { PreviewInbox(messages) }
        select("Budget")
        messages = listOf(invoice)
        compose.waitForIdle()
        selectionBar.assertDoesNotExist()
        select("Invoice")
        messages = listOf(budget, invoice)
        compose.waitForIdle()
        compose.onNode(hasText("Invoice") and isSelected()).assertIsDisplayed()
        compose.onNode(hasText("Budget") and isSelected()).assertDoesNotExist()
    }

    @Test
    fun aHitTheServerDropsLeavesTheSelection() {
        val search = InboxSearch(query = "invoice")
        var found by mutableStateOf(FoundMail(search, setOf("email:a")))
        val filed = mutableListOf<String>()
        val actions = ReadViewFixtures.actions(systemFolders) { message, _ -> filed += message.id }
        compose.show {
            OtusTheme {
                InboxScreen(
                    listOf(budget, invoice),
                    context = inboxContext { defaultSearch = search },
                    status = InboxStatus(found = found),
                    messageActions = actions,
                )
            }
        }
        select("Budget")
        select("Invoice")
        found = FoundMail(search, emptySet())
        compose.waitForIdle()
        compose.onNode(hasContentDescription("Delete") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf(invoice.id), filed)
    }

    @Test
    fun aReminderChosenFromASwipeEndsTheSelection() {
        var chosen: () -> Unit = {}
        val reminders = MessageReminders({ true }, { _, _, onChosen -> chosen = onChosen }, {})
        val saved = ActionBehavior(endToStart = MailAction.RemindMe)
        val actions = ReadViewFixtures.actions(systemFolders, reminders, saved = saved)
        compose.show {
            OtusTheme { InboxScreen(listOf(budget, invoice), context = inboxContext(), messageActions = actions) }
        }
        select("Budget")
        compose.onNodeWithText("Budget").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.runOnIdle { chosen() }
        compose.waitForIdle()
        compose.onNode(hasText("Budget") and isSelected()).assertDoesNotExist()
    }

    private fun select(subject: String) {
        compose.onNodeWithText(subject).performTouchInput {
            click(Offset(EntryTokens.avatarSideWidth.toPx() / 2, centerY))
        }
        compose.waitForIdle()
    }

    private companion object {
        const val SHELL = "Move, 1 message"
        val budget =
            previewText.copy(id = "a", emailId = "a", subject = "Budget", body = "Approved", conversation = null)
        val invoice = budget.copy(id = "b", emailId = "b", subject = "Invoice")
    }
}
