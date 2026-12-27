package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.SharedSettings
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
        compose.waitForText("Add to another contact")
        compose.screenshot("contacts/sender_new")
    }

    @Test
    fun aSenderWithNoOtherContactToAddTo() {
        openSender()
        compose.waitForText("Save contact")
        compose.screenshot("contacts/sender_new_only")
    }

    @Test
    fun aSenderCannotBeSavedWithoutContacts() {
        openSender(withContacts = false)
        compose.waitForText("Write")
        compose.settlePages()
        compose.onNodeWithText("Save contact").assertDoesNotExist()
    }

    @Test
    fun aSenderWhoSharesAContactsName() {
        openSender(alan, FakeContactBooks.card("grace", "Grace Hopper", fields = email("grace@navy.example")))
        compose.waitForText("Add this address there")
        compose.screenshot("contacts/sender_match")
    }

    @Test
    fun aSavedSender() {
        openSender(alan, GRACE_CARD)
        compose.waitForText("Open contact")
        compose.screenshot("contacts/sender_saved")
    }

    @Test
    fun aSavedSenderInLight() {
        openSender(alan, GRACE_CARD, theme = ThemeBase.Light)
        compose.waitForText("Open contact")
        compose.screenshot("contacts/sender_saved_light")
    }

    @Test
    fun aSenderOnTwoCardsListsBoth() {
        openSender(
            GRACE_CARD,
            FakeContactBooks.card("navy", "Rear Admiral Hopper", fields = email("grace@example.org")),
        )
        compose.waitForText("In your contacts")
        compose.screenshot("contacts/sender_saved_twice")
    }

    @Test
    fun theContactLeadsBackToTheMail() {
        openSender(GRACE_CARD)
        compose.waitForText("Open contact")
        compose.onNodeWithText("Open contact").performClick()
        leaveBackToTheMail()
    }

    @Test
    fun allTheirMailOpensAsAListAndLeadsBackToTheMail() {
        openSender(GRACE_CARD)
        compose.onNodeWithText("Show all mail").performClick()
        leaveBackToTheMail("contacts/sender_all_mail")
    }

    @Test
    fun pickingTheContactToAddTheSenderTo() {
        openSender(alan)
        compose.waitForText("Add to another contact")
        compose.onNodeWithText("Add to another contact").performClick()
        compose.waitForText("Alan Turing")
        compose.screenshot("contacts/sender_picking")
    }

    /** Waits for the page that covers the mail, captures it as [shot] if given, and goes back. */
    private fun leaveBackToTheMail(shot: String? = null) {
        compose.waitFor { compose.onAllNodes(hasContentDescription(SHOW_DETAILS)).fetchSemanticsNodes().isEmpty() }
        if (shot != null) compose.screenshot(shot)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForNode(hasContentDescription(SHOW_DETAILS))
    }

    /** Signs in as Ada, whose books hold [cards], and taps the sender in the open message's details. */
    private fun openSender(
        vararg cards: String,
        theme: ThemeBase = ThemeBase.Otus,
        withContacts: Boolean = true,
    ) {
        server.contacts = FakeContactBooks(cards.toMutableList()).takeIf { withContacts }
        val settings =
            SharedSettings(theme = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(theme)) })
        compose.show { App(settings, server.services(), MailBehaviorState()) }
        compose.waitForText("Welcome")
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasContentDescription(SHOW_DETAILS))
        compose.onNodeWithContentDescription(SHOW_DETAILS).performClick()
        compose.waitForNode(hasContentDescription(SENDER) and hasClickAction())
        compose.onNodeWithContentDescription(SENDER).performClick()
        compose.waitForText("grace@example.org")
        if (withContacts) compose.waitForCall(server, "ContactCard/query")
    }

    private companion object {
        fun email(address: String) = """"emails": {"e1": {"address": "$address"}}"""

        val GRACE_CARD = FakeContactBooks.card("grace", "Grace Hopper", fields = email("grace@example.org"))
        const val SHOW_DETAILS = "From Grace Hopper. Show details"
        const val SENDER = "Grace Hopper, grace@example.org"
    }
}
