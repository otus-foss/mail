package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.settings.domain.MailBehavior
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingTest {
    /** Runs before the activity starts, so the app reads a device that has not finished the first run. */
    @get:Rule(order = 0)
    val firstRun =
        object : ExternalResource() {
            override fun before() {
                // The app may have read the saved behavior since it started, so the change goes through its state.
                ApplicationProvider.getApplicationContext<OtusMailApplication>().behavior.update {
                    MailBehavior(onboarded = false)
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aDeviceWithoutAnAccountOpensOnTheFirstRunAndCannotSkipTheSignIn() {
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithContentDescription("Step 1 of 6").assertIsDisplayed()
        compose.onNodeWithText("Your inbox is empty").assertDoesNotExist()
        compose.onNodeWithText("Connect an account").performClick()
        compose.onNodeWithText("Connect your account").assertIsDisplayed()
        compose.onNodeWithContentDescription("Step 2 of 6").assertIsDisplayed()
        // Without an account the step offers no way on, only the sign-in.
        compose.onNodeWithText("Continue").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Step 1 of 6").assertIsDisplayed()
    }

    @Test
    fun theWelcomeStepSaysWhichProvidersWork() {
        compose.waitForNode(hasText("Which providers work?"))
        compose.onNodeWithText("Which providers work?").performClick()
        compose.onNodeWithText("Stalwart").assertIsDisplayed()
        compose.onNodeWithText("Any other JMAP server").assertIsDisplayed()
    }
}
