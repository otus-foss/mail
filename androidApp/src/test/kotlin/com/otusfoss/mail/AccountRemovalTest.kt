package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.app.App
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Removing a connected account asks first; only confirming forgets it. */
@RunWith(RobolectricTestRunner::class)
class AccountRemovalTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    private fun openAccounts() {
        compose.show { App(services = server.services()) }
        compose.openSettings("Email accounts")
    }

    @Test
    fun cancellingKeepsTheAccountAndConfirmingRemovesIt() {
        openAccounts()
        compose.onNodeWithContentDescription("Remove Ada").performClick()
        compose.onNodeWithText("Remove Ada?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Remove Ada?").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove Ada").assertIsDisplayed()

        compose.onNodeWithContentDescription("Remove Ada").performClick()
        compose.onNode(hasText("Remove") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForNode(hasText("No accounts connected yet."))
        compose.onNodeWithContentDescription("Remove Ada").assertDoesNotExist()
    }
}
