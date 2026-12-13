package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState

/**
 * Shows the whole app over a [FakeFolderServer], with Ada's Inbox, Receipts, and Amazon folders,
 * and opens Settings, then each of [pages] in turn by its row, such as "Mail behavior" and "Sidebar".
 */
internal fun AndroidComposeTestRule<*, MainActivity>.showSettingsPage(
    behavior: MailBehaviorState,
    vararg pages: String,
    server: FakeFolderServer = FakeFolderServer(),
) {
    show { App(services = server.services(), behaviorState = behavior) }
    openSettings()
    pages.forEach { tapRow(it) }
    waitForIdle()
}

/** Taps the settings row titled [title], scrolling it into view first. */
internal fun AndroidComposeTestRule<*, MainActivity>.tapRow(title: String) {
    onNode(hasText(title) and hasClickAction()).performScrollTo().performClick()
}
