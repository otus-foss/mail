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
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.app.MailPickers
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
        compose.openContacts(server)
        compose.screenshot("contacts/list")
    }

    @Test
    fun theListInLight() {
        compose.openContacts(server, theme = ThemeBase.Light)
        compose.screenshot("contacts/list_light")
    }

    @Test
    fun aFailedLoadOffersARetry() {
        val books = FakeContactBooks().apply { offline = true }
        server.contacts = books
        compose.openContacts(server, waitFor = "Couldn’t load your contacts")
        compose.screenshot("contacts/failed")
        books.offline = false
        compose.onNodeWithText("Retry").performClick()
        compose.waitForText("Grace Hopper")
    }

    @Test
    fun selectingPeopleTurnsTheBarToActions() {
        compose.openContacts(server)
        compose.onNode(hasText("Alan Turing") and hasClickAction()).performTouchInput { longClick() }
        compose.onNode(hasText("Charles Babbage") and hasClickAction()).performClick()
        compose.screenshot("contacts/selecting")
    }

    @Test
    fun aSelectionOfPeopleTakesNoGroup() {
        compose.openContacts(server)
        compose.onNode(hasText("Alan Turing") and hasClickAction()).performTouchInput { longClick() }
        compose.onNode(hasText("Compiler team") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1 selected").assertExists()
        compose.onNode(hasText("Alan Turing") and hasClickAction()).assertExists()
    }

    @Test
    fun aSearchWithoutMatches() {
        compose.openContacts(server)
        compose.onNode(hasSetTextAction()).performTextInput("zebra")
        compose.waitForText("No matching people")
        compose.screenshot("contacts/no_matches")
    }

    @Test
    fun anEmptyBook() {
        server.contacts = FakeContactBooks(mutableListOf())
        val pickers = MailPickers(attachmentFiles = { emptyList() }, savedFiles = ScreenFiles())
        compose.openContacts(server, waitFor = "Import a file", pickers = pickers)
        compose.screenshot("contacts/empty")
    }

    @Test
    fun aServerWithoutContacts() {
        server.contacts = null
        compose.openContacts(server, waitFor = "Contacts aren’t available")
        compose.screenshot("contacts/unavailable")
    }

    @Test
    fun aPersonsPage() {
        compose.openContacts(server)
        compose.openGrace()
        compose.screenshot("contacts/person")
    }

    @Test
    fun aPersonsPageInLight() {
        compose.openContacts(server, theme = ThemeBase.Light)
        compose.openGrace()
        compose.screenshot("contacts/person_light")
    }

    @Test
    fun aGroupsMembers() {
        compose.openContacts(server)
        compose.onNode(hasText("Compiler team") and hasClickAction()).performClick()
        compose.waitForText("Barbara Liskov")
        compose.screenshot("contacts/group")
    }

    @Test
    fun theEditorForANewContact() {
        compose.openContacts(server)
        compose.onNodeWithContentDescription("New contact").performClick()
        compose.waitForText("New contact")
        compose.screenshot("contacts/editor_new")
    }

    @Test
    fun theEditorForAnExistingContact() {
        compose.openContacts(server)
        compose.openGracesEditor()
        compose.screenshot("contacts/editor_edit")
    }

    @Test
    fun theEditorInLight() {
        compose.openContacts(server, theme = ThemeBase.Light)
        compose.openGracesEditor()
        compose.screenshot("contacts/editor_edit_light")
    }

    @Test
    fun theSelectionsMenuAndDeleting() {
        compose.openContacts(server)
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
}
