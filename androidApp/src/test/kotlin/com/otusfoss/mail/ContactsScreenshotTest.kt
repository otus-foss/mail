package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Contacts list, one person, a group, and the contact editor, over [FakeContactBooks]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ContactsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer().apply { contacts = FakeContactBooks() }

    @Test
    fun theListWithGroupsAndPeople() {
        openContacts()
        compose.screenshot("contacts/list")
    }

    @Test
    fun selectingPeopleTurnsTheBarToActions() {
        openContacts()
        compose.onNode(hasText("Alan Turing") and hasClickAction()).performTouchInput { longClick() }
        compose.onNode(hasText("Charles Babbage") and hasClickAction()).performClick()
        compose.screenshot("contacts/selecting")
    }

    @Test
    fun aSearchWithoutMatches() {
        openContacts()
        compose.onNode(hasSetTextAction()).performTextInput("zebra")
        compose.waitForText("No matching people")
        compose.screenshot("contacts/no_matches")
    }

    @Test
    fun anEmptyBook() {
        server.contacts = FakeContactBooks(mutableListOf())
        openContacts(waitFor = "No contacts yet")
        compose.screenshot("contacts/empty")
    }

    @Test
    fun aServerWithoutContacts() {
        server.contacts = null
        openContacts(waitFor = "Contacts aren’t available")
        compose.screenshot("contacts/unavailable")
    }

    @Test
    fun aPersonsPage() {
        openContacts()
        openGrace()
        compose.screenshot("contacts/person")
    }

    @Test
    fun aGroupsMembers() {
        openContacts()
        compose.onNode(hasText("Compiler team") and hasClickAction()).performClick()
        compose.waitForText("Barbara Liskov")
        compose.screenshot("contacts/group")
    }

    @Test
    fun theEditorForANewContact() {
        openContacts()
        compose.onNodeWithContentDescription("New contact").performClick()
        compose.waitForText("New contact")
        compose.screenshot("contacts/editor_new")
    }

    @Test
    fun theEditorForAnExistingContact() {
        openContacts()
        openGrace()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.waitForText("Edit contact")
        compose.screenshot("contacts/editor_edit")
    }

    @Test
    fun theSelectionsMenuAndDeleting() {
        openContacts()
        compose.onNode(hasText("Alan Turing") and hasClickAction()).performTouchInput { longClick() }
        compose.onNode(hasText("Charles Babbage") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForText("Add to Compiler team")
        compose.screenshot("contacts/selection_menu")
        compose.onNodeWithText("Delete").performClick()
        compose.waitForText("Delete 2 contacts?")
        // The rows tapped above still show their touch ripple under the popup's scrim. The
        // platform ripple fades on the real clock, not the test clock, so the shot waits it out.
        Thread.sleep(RIPPLE_FADE_MILLIS)
        compose.screenshot("contacts/delete_confirm")
    }

    private companion object {
        /** Longer than a platform touch ripple takes to fade out after the finger lifts. */
        const val RIPPLE_FADE_MILLIS = 1_000L
    }

    /** Finds Grace with the search, since her row sits under the bar, and opens her page. */
    private fun openGrace() {
        compose.onNode(hasSetTextAction()).performTextInput("Grace")
        compose.onNode(hasText("Grace Hopper") and hasClickAction()).performClick()
        compose.waitForText("grace@home.example")
    }

    /** Signs in as Ada and opens Contacts from the sidebar, waiting for [waitFor]. */
    private fun openContacts(waitFor: String = "Grace Hopper") {
        compose.show { App(services = server.services(), behaviorState = MailBehaviorState()) }
        compose.waitForText("Welcome")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithText("Contacts", useUnmergedTree = true).performClick()
        compose.waitForText(waitFor)
        compose.waitForIdle()
    }
}
