package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.settings.presentation.components.SettingSpecRow
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.components.alertButtonsRow
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviewStore
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.notifications.presentation.screens.NotificationOverridesScreen
import com.otusfoss.mail.feature.notifications.presentation.screens.NotificationsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Notifications › Accounts and addresses for Ada's and Grace's accounts, and the Alert buttons sheet. */
@RunWith(RobolectricTestRunner::class)
class NotificationOverridesScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val accounts =
        listOf(
            ConnectedAccount(
                "ada",
                "Ada",
                "ada@example.org",
                "example.org",
                listOf("ada@example.org", "ada@work.example"),
            ),
            ConnectedAccount("grace", "Grace", "grace@example.org", "example.org", listOf("grace@example.org")),
        )

    private fun show(
        saved: PreviewChoices = PreviewChoices(),
        shown: List<ConnectedAccount> = accounts,
    ) {
        compose.show {
            val scope = rememberCoroutineScope()
            val state = remember { NotificationSettingsState(FakeNotificationPush(emptyList()), scope, store(saved)) }
            OtusTheme { NotificationOverridesScreen(state, shown, onBack = {}) }
        }
        compose.waitForIdle()
    }

    /** Keeps [saved] in memory, as the device would. */
    private fun store(saved: PreviewChoices) =
        object : NotificationPreviewStore {
            var choices = saved

            override fun read() = choices

            override fun write(choices: PreviewChoices) {
                this.choices = choices
            }
        }

    @Test
    fun everyRowFollowsAllMail() {
        show()
        compose.screenshot("notifications/overrides")
    }

    @Test
    fun anAccountAndAnAddressWithTheirOwnChoice() {
        show(
            PreviewChoices(
                logins = mapOf("ada" to NotificationPreviews.Hidden),
                addresses = mapOf("grace" to mapOf("grace@example.org" to NotificationPreviews.Hidden)),
            ),
        )
        compose.screenshot("notifications/overrides_own")
    }

    @Test
    fun anAddressUnderAWildcardNamesTheWildcardsChoice() {
        val addresses = listOf("*@example.org", "ada@example.org")
        show(
            PreviewChoices(
                logins = mapOf("ada" to NotificationPreviews.Hidden),
                addresses = mapOf("ada" to mapOf("*@example.org" to NotificationPreviews.Device)),
            ),
            listOf(ConnectedAccount("ada", "Ada", "ada@example.org", "example.org", addresses)),
        )
        compose.onNode(hasText("ada@example.org") and hasText("Device setting")).assertExists()
    }

    @Test
    fun alertButtonsSheet() {
        val behavior = MailBehaviorState()
        compose.show {
            val scope = rememberCoroutineScope()
            val state =
                remember {
                    NotificationSettingsState(
                        FakeNotificationPush(emptyList()),
                        scope,
                        store(PreviewChoices()),
                    )
                }
            OtusTheme {
                NotificationsScreen(
                    state,
                    accounts,
                    onBack = {},
                    buttons = { SettingSpecRow(alertButtonsRow(behavior)) },
                    onOpenOverrides = {},
                )
            }
        }
        compose.tapRow("Alert buttons")
        compose.screenshot("notifications/alert_buttons_sheet")
    }

    @Test
    fun anAddressOpensItsChoice() {
        show(PreviewChoices(logins = mapOf("ada" to NotificationPreviews.Hidden)))
        compose.onNodeWithText("ada@work.example").performClick()
        compose.screenshot("notifications/overrides_sheet")
    }
}
