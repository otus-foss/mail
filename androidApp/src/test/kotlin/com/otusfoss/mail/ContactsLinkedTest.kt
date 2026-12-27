package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Two cards shown as one person, over [FakeContactBooks]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ContactsLinkedTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val books =
        FakeContactBooks(mutableListOf(card("grace", "Grace Hopper"), card("navy", "Rear Admiral Hopper")))
    private val server = FakeFolderServer().apply { contacts = books }

    @Test
    fun theSendersSheetListsBothCards() {
        showAsOne()
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithText("Inbox", useUnmergedTree = true).performClick()
        compose.waitForText("Welcome")
        compose.onNodeWithText("Welcome").performClick()
        val details = hasContentDescription("From Grace Hopper. Show details")
        compose.waitForNode(details)
        compose.onNode(details).performClick()
        val sender = hasContentDescription("Grace Hopper, grace@example.org") and hasClickAction()
        compose.waitForNode(sender)
        compose.onNode(sender).performClick()
        compose.waitForText("In your contacts")
    }

    @Test
    fun noMergeIsOfferedOnceNoBookCanTakeIt() {
        showAsOne()
        books.readOnly = true
        val reads = server.calls.count { "AddressBook/get" in it }
        compose.onNode(hasText("Grace Hopper") and hasClickAction()).performClick()
        compose.waitFor { server.calls.count { "AddressBook/get" in it } > reads }
        compose.settlePages()
        compose.onNodeWithText("Merge 2 cards").assertDoesNotExist()
    }

    private fun showAsOne() {
        compose.openContacts(server)
        compose.onNode(hasText("Grace Hopper") and hasClickAction()).performTouchInput { longClick() }
        compose.onNode(hasText("Rear Admiral Hopper") and hasClickAction()).performClick()
        // Two cards with one address make Merge the bar's button.
        val merge = hasContentDescription("Merge 2 cards that share", substring = true) and hasClickAction()
        compose.waitForNode(merge)
        compose.onNode(merge).performClick()
        compose.waitForText("Show as one")
        compose.onNode(hasText("Show as one") and hasClickAction()).performClick()
        compose.waitFor { compose.onAllNodes(hasText("Rear Admiral Hopper")).fetchSemanticsNodes().isEmpty() }
    }

    private fun card(
        id: String,
        name: String,
    ) = FakeContactBooks.card(id, name, fields = """"emails": {"e1": {"address": "grace@example.org"}}""")
}
