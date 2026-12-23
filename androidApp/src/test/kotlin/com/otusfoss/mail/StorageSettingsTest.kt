package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState
import com.otusfoss.mail.feature.mailsettings.presentation.screens.StorageScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reaching Storage from Mail behavior, and when choosing how long mail stays trims. */
@RunWith(RobolectricTestRunner::class)
class StorageSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()

    @Test
    fun mailBehaviorOpensStorageWhereAChoiceIsSavedForTheAccount() {
        val server = FakeFolderServer()
        val host = MailPlatform(savedBehavior = { behavior })
        compose.show { App(services = server.services(host = host), behaviorState = behavior) }
        compose.openSettings()
        compose.tapRow("Mail behavior")
        compose.tapRow("Storage")

        compose.onNodeWithText("All mail stays on the server.").assertIsDisplayed()
        compose.tapRow("Keep mail for")
        compose.onNodeWithText("30 days").performClick()
        compose.waitForIdle()

        assertEquals(mapOf("ada" to KeepMail.Month), behavior.behavior.keepMail)
    }

    @Test
    fun onlyAShorterTimeTrimsAndOnlyOnceTheSheetCloses() {
        var trims = 0
        var bytes = 4_096L
        val trim = {
            trims++
            bytes = 1_024
        }
        compose.show {
            val scope = rememberCoroutineScope()
            val state =
                remember { StorageState(behavior, { mapOf("ada" to StorageUse(bytes, 0)) }, { trim() }, scope) }
            val account = ConnectedAccount("ada", "Ada", "ada@example.org", "example.org")
            OtusTheme { StorageScreen(state, listOf(account), onBack = {}) }
        }
        compose.waitForIdle()

        choose("1 year")
        assertEquals(0, trims)

        compose.tapRow("Keep mail for")
        compose.onNodeWithText("30 days").performClick()
        compose.waitForIdle()
        assertEquals(0, trims)
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()

        assertEquals(1, trims)
        compose.onNodeWithText("Mail 1\u00A0KB · Attachments 0\u00A0bytes").assertIsDisplayed()
    }

    private fun choose(time: String) {
        compose.tapRow("Keep mail for")
        compose.onNodeWithText(time).performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()
    }
}
