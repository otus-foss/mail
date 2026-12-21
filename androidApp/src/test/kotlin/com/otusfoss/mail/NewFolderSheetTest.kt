package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The New folder sheet's rules and color, given to the folder once the server creates it. */
@RunWith(RobolectricTestRunner::class)
class NewFolderSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()
    private val colors = inMemoryFolderColorStore()

    private fun openNewFolder() {
        compose.show {
            App(services = server.services(folderColorStore = colors), behaviorState = MailBehaviorState())
        }
        // Suggestions come from loaded mail, and Add rule from the loaded script.
        compose.waitForText("Welcome")
        compose.waitForCall(server, "SieveScript/get")
        compose.openSettings("Folders & rules")
        compose.waitForText("Receipts")
        compose.onNode(hasContentDescription("New folder") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Name").performTextInput("Travel")
    }

    @Test
    fun aNewFolderStartsWithTheRulesAndColorChosenBeforeCreate() {
        openNewFolder()
        compose.onNodeWithText("Add rule").performClick()
        compose.onNodeWithText("Sort into Travel").assertExists()
        compose.onAllNodes(hasSetTextAction()).onLast().performTextInput("grace")
        compose.onNode(hasText("grace@example.org") and isSelectable()).performClick()
        compose.onNodeWithContentDescription("Add").performClick()
        compose.waitForText("grace@example.org")

        // No folder has a color yet, so the first one is preselected.
        compose.onNodeWithText("Red").performClick()
        compose.onNodeWithText("Blue").performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForNoNode(hasContentDescription("Done"))
        compose.onNodeWithText("Blue").assertExists()

        compose.onNodeWithContentDescription("Create").performClick()
        compose.waitForCall(server, "SieveScript/set")
        assertTrue(server.script.orEmpty(), "grace@example.org" in server.script.orEmpty())
        assertEquals(listOf("Blue"), colors.read().values.toList())
    }
}
