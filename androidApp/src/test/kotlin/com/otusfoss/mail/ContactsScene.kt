package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPickers
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState

/** Signs in as Ada at [server] and opens Contacts from the sidebar, waiting for [waitFor]. */
internal fun AndroidComposeTestRule<*, MainActivity>.openContacts(
    server: FakeFolderServer,
    waitFor: String = "Grace Hopper",
    theme: ThemeBase = ThemeBase.Otus,
    pickers: MailPickers = MailPickers(),
) {
    val settings = SharedSettings(theme = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(theme)) })
    show { App(settings, server.services(pickers = pickers), MailBehaviorState()) }
    waitForText("Welcome")
    onNodeWithContentDescription("Open navigation").performClick()
    onNodeWithText("Contacts", useUnmergedTree = true).performClick()
    waitForText(waitFor)
    waitForIdle()
}

/** Finds Grace with the search, since her row sits under the bar, and opens her page. */
internal fun AndroidComposeTestRule<*, MainActivity>.openGrace() {
    onNode(hasSetTextAction()).performTextInput("Grace")
    onNode(hasText("Grace Hopper") and hasClickAction()).performClick()
    waitForText("grace@home.example")
}

/** Opens Grace's page and then its editor. */
internal fun AndroidComposeTestRule<*, MainActivity>.openGracesEditor() {
    openGrace()
    chooseOption("Edit")
    waitForText("Edit contact")
}

/** Picks [option] in the bar's menu. */
internal fun AndroidComposeTestRule<*, MainActivity>.chooseOption(option: String) {
    onNodeWithContentDescription("More options").performClick()
    waitForText(option)
    onNodeWithText(option).performClick()
}
