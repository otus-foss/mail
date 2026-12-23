package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sheet for a message's sender, grace@example.org, over the cards in [FakeContactBooks]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class PersonContactSheetScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()
    private val alan = FakeContactBooks.card("alan", "Alan Turing", fields = email("alan@bletchley.example"))

    @Test
    fun aSenderWhoIsNotAContact() {
        openSender(alan)
        compose.waitForText("Add to another contact…")
        compose.screenshot("contacts/sender_new")
    }

    @Test
    fun aSenderWithNoOtherContactToAddTo() {
        openSender()
        compose.waitForText("New contact")
        compose.screenshot("contacts/sender_new_only")
    }

    @Test
    fun aSenderWhoSharesAContactsName() {
        openSender(alan, FakeContactBooks.card("grace", "Grace Hopper", fields = email("grace@navy.example")))
        compose.waitForText("Add this address there")
        compose.screenshot("contacts/sender_match")
    }

    @Test
    fun aSavedSender() {
        openSender(alan, FakeContactBooks.card("grace", "Grace Hopper", fields = email("grace@example.org")))
        compose.waitForText("In your contacts")
        compose.screenshot("contacts/sender_saved")
    }

    @Test
    fun pickingTheContactToAddTheSenderTo() {
        openSender(alan)
        compose.waitForText("Add to another contact…")
        compose.onNodeWithText("Add to another contact…").performClick()
        compose.waitForText("Alan Turing")
        compose.screenshot("contacts/sender_picking")
    }

    private fun email(address: String) = """"emails": {"e1": {"address": "$address"}}"""

    /** Signs in as Ada, whose books hold [cards], and taps the sender in the open message's details. */
    private fun openSender(vararg cards: String) {
        server.contacts = FakeContactBooks(cards.toMutableList())
        compose.show { App(services = server.services(), behaviorState = MailBehaviorState()) }
        compose.waitForText("Welcome")
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasContentDescription(SHOW_DETAILS))
        compose.onNodeWithContentDescription(SHOW_DETAILS).performClick()
        compose.waitForNode(hasContentDescription(SENDER) and hasClickAction())
        compose.onNodeWithContentDescription(SENDER).performClick()
        compose.waitForText("grace@example.org")
        compose.waitForCall(server, "ContactCard/query")
    }

    private companion object {
        const val SHOW_DETAILS = "From Grace Hopper. Show details"
        const val SENDER = "Grace Hopper, grace@example.org"
    }
}
