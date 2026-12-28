package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.accounts.data.LoginOfferedAccounts
import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.accounts.domain.ConnectFailure
import com.otusfoss.core.accounts.domain.ConnectOutcome
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.accounts.domain.JmapAccountDraft
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.FirstRunPrivacyRows
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.notifications.domain.PushDistributor
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.notifications.presentation.components.DeliveryChoices
import com.otusfoss.mail.feature.onboarding.presentation.components.OnboardingSlots
import com.otusfoss.mail.feature.onboarding.presentation.screens.OnboardingScreen
import com.otusfoss.mail.feature.theme.presentation.components.ThemeHueSlider
import kotlinx.coroutines.awaitCancellation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every step of the first run, with Ada's account already connected so Continue leads on, and the
 * sheet that says which providers work.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class OnboardingScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun welcomeAndProviders() {
        showOnboarding()
        compose.screenshot("onboarding/welcome")
        compose.onNodeWithText("Which providers work?").performClick()
        compose.waitForText("Stalwart")
        compose.screenshot("onboarding/providers_sheet")
    }

    @Test
    fun everyStepAfterTheWelcome() {
        showOnboarding()
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Connect your account")
        compose.screenshot("onboarding/connect")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForText("Choose your privacy")
        compose.screenshot("onboarding/privacy")
        // See settings picks the card too, and shows the rows the preset filled in.
        compose.onAllNodesWithText("See settings")[0].performClick()
        compose.screenshot("onboarding/privacy_settings")
        compose.onNodeWithText("Use Full privacy").performClick()
        compose.waitForText("Get mail as it arrives")
        compose.screenshot("onboarding/notifications")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForText("Pick a look")
        compose.screenshot("onboarding/look")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForNode(hasText("You're set"))
        compose.screenshot("onboarding/ready")
    }

    @Test
    fun connectWithACalendarAccount() {
        showOnboarding(CalendarLogins("grace@example.org"), NoAccounts)
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Continue as grace@example.org")
        compose.screenshot("onboarding/connect_calendar")
    }

    @Test
    fun connectingWithACalendarAccount() {
        showOnboarding(CalendarLogins("grace@example.org"), NoAnswer)
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Continue as grace@example.org")
        compose.onNodeWithText("Continue as grace@example.org").performClick()
        compose.waitForNode(hasText("Continue as grace@example.org") and isNotEnabled())
        compose.screenshot("onboarding/connect_calendar_connecting")
    }

    @Test
    fun connectWithTwoCalendarAccounts() {
        showOnboarding(CalendarLogins("grace@example.org", "grace@navy.example"), NoAccounts)
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Connect 2 Calendar accounts")
        compose.screenshot("onboarding/connect_calendar_two")
    }

    @Test
    fun anotherPresetClosesTheRowsOfTheOneBefore() {
        showPrivacy()
        compose.onAllNodesWithText("See settings")[0].performClick()
        compose.onNodeWithText("Load images").assertExists()
        compose.onNodeWithText("Convenient").performScrollTo().performClick()
        compose.onNodeWithText("Load images").assertDoesNotExist()
    }

    @Test
    fun comingBackToPrivacyKeepsThePick() {
        showPrivacy()
        compose.onNodeWithText("Convenient").performScrollTo().performClick()
        compose.onNodeWithText("Use Convenient").performClick()
        compose.waitForText("Get mail as it arrives")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForText("Choose your privacy")
        compose.onNodeWithText("Use Convenient").assertIsEnabled()
    }

    @Test
    fun theAccountAnswerStaysOnTheSignInStep() {
        // Signing in during this run leaves a finished sign-in behind, unlike an account already there.
        showOnboarding(CalendarLogins("grace@example.org"), NoAccounts)
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Continue as grace@example.org")
        compose.onNodeWithText("Continue as grace@example.org").performClick()
        compose.waitForText("Choose your privacy")
        compose.onNodeWithText("Convenient").performScrollTo().performClick()
        compose.onNodeWithText("Use Convenient").performClick()
        compose.waitForText("Get mail as it arrives")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForText("Pick a look")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForNode(hasText("You're set"))
        compose.onNodeWithText("Account").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Connect your account").assertExists()
    }

    private fun showPrivacy() {
        showOnboarding()
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Connect your account")
        compose.onNodeWithText("Continue").performClick()
        compose.waitForText("Choose your privacy")
    }

    /** The first run as `app` draws it, with ntfy installed to deliver new mail and Calendar with [calendar]. */
    private fun showOnboarding(
        calendar: CalendarLogins = CalendarLogins(),
        saved: AccountRepository = AdaOnly,
    ) {
        compose.show {
            val scope = rememberCoroutineScope()
            val accounts = remember { AccountsState(saved, scope, offered = LoginOfferedAccounts(calendar)) }
            val behavior = remember { MailBehaviorState(initial = MailBehavior(onboarded = false)) }
            val theme = remember { ThemeSettingsState(inMemoryChoice()) }
            val push = remember { FakeNotificationPush(listOf(PushDistributor("io.heckel.ntfy", "ntfy"))) }
            val notifications = remember { NotificationSettingsState(push, scope) }
            OtusTheme(theme.palette) {
                OnboardingScreen(
                    accounts,
                    AccountService("mail", "urn:ietf:params:jmap:mail", "Mailbox"),
                    behavior,
                    theme,
                    OnboardingSlots(
                        device = DevicePrivacy(screen = true),
                        privacySettings = { FirstRunPrivacyRows(behavior, DevicePrivacy()) },
                        onPreset = {},
                        delivery = { DeliveryChoices(notifications, private = true) },
                        deliveryLabel = "ntfy",
                        onDeliveryAccepted = {},
                        allowNotifications = null,
                        themeControls = { onTry -> ThemeHueSlider(theme.choice, onTry) },
                    ),
                    onAddAccount = {},
                    onFinish = {},
                )
            }
        }
        compose.waitForText("Otus Mail")
    }

    private object NoAccounts : AccountRepository by AdaOnly {
        override suspend fun accounts() = emptyList<ConnectedAccount>()
    }

    /** A server that never answers a sign-in. */
    private object NoAnswer : AccountRepository by NoAccounts {
        override suspend fun connect(draft: JmapAccountDraft) = awaitCancellation()
    }

    /** A device that already holds Ada's account, so the sign-in step offers Continue. */
    private object AdaOnly : AccountRepository {
        private val ada = ConnectedAccount("ada", "Ada", "ada@example.org", "mail.example.org")

        override suspend fun accounts() = listOf(ada)

        override suspend fun connect(draft: JmapAccountDraft) = ConnectOutcome.Connected(ada)

        override suspend fun checkServer(sessionUrl: String): ConnectFailure? = null

        override suspend fun remove(id: String) = Unit
    }
}
