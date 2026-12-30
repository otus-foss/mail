package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.settings.data.behaviorParts
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileAccounts
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileDialogs
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileState
import com.otusfoss.mail.feature.mailsettings.presentation.screens.PrivacyScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The import sheet after Android ended the app while it showed: only the saved screen state is left. */
@RunWith(RobolectricTestRunner::class)
class SettingsFileRestoreTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()
    private val scope = CoroutineScope(Dispatchers.Main)

    private fun files() =
        SettingsFileState(
            behaviorParts({ behavior.behavior }, behavior::update),
            SettingsFileAccounts({ emptyList() }, { emptyList() }),
            SettingsFileDialogs(
                { listOf(PickedFile("settings.json", "", 0) { SETTINGS.encodeToByteArray() }) },
            ) { _, _ ->
                null
            },
            scope,
            notify = {},
        )

    @Test
    fun theSheetAndItsChoicesComeBackAndNothingHasChanged() {
        var running by mutableStateOf(true)
        compose.show {
            val saved = rememberSaveableStateHolder()
            OtusTheme(ThemeChoice().palette) {
                val route =
                    remember {
                        ImageRouteState(
                            behavior,
                            InMemoryRelayTokenStore(),
                            { RelayHealthResult.Reachable },
                            scope,
                        )
                    }
                if (running) {
                    saved.SaveableStateProvider("page") {
                        PrivacyScreen(behavior, route, onOpenAllowed = {}, onBack = {}, files = remember { files() })
                    }
                }
            }
        }
        val before = behavior.behavior
        compose.tapRow("Import settings")
        compose.waitForFile { compose.sheetIsOpen() }
        compose.onNodeWithText("Replace").performClick()

        // Leaving drops the state holder and keeps what the page saved, as when Android ends the app.
        running = false
        compose.waitForIdle()
        running = true
        compose.waitForFile { compose.sheetIsOpen() }
        compose.onNodeWithText("settings.json").assertIsDisplayed()
        compose.onNodeWithText("Replace").assertIsSelected()
        assertEquals(before, behavior.behavior)
        compose.onNodeWithText("Import").performClick()
        compose.waitForFile { behavior.behavior.read.showQuotes }
    }
}
