package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Write stays open with everything in it when the activity is recreated, as after a rotation. */
@RunWith(RobolectricTestRunner::class)
class WrittenDraftRecreationTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun type(
        field: String,
        text: String,
    ) = compose.onNodeWithContentDescription(field).performTextInput(text)

    private fun waitForField(
        field: String,
        text: String,
    ) = compose.waitForNode(hasContentDescription(field) and hasText(text))

    @Test
    fun theLaunchAnimationStaysAwayAfterTheFirstRun() {
        val services = FakeFolderServer().services()
        val behavior = MailBehaviorState().apply { update { it.copy(onboarded = false) } }
        launchApp(services, behavior).use { app ->
            compose.waitForText("Welcome")
            services.requests.compose(ComposeRequest.New())
            compose.waitForText("New message")
            // The animation takes a tap while it plays, and an idle wait would run it out.
            compose.mainClock.autoAdvance = false
            app.recreate()
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.mainClock.autoAdvance = true
            compose.waitForNoNode(hasText("New message"))
        }
    }

    @Test
    fun aDraftSurvivesTwice() {
        val services = FakeFolderServer().services()
        launchApp(services).use { app ->
            compose.waitForText("Welcome")
            services.requests.compose(ComposeRequest.New())
            compose.waitForText("New message")
            type("Subject", "Lunch")
            type("Write your message", "Thursday works for me.")
            compose.onNodeWithContentDescription("Add Cc").performClick()
            type("Cc", "gra")
            repeat(2) {
                app.recreate()
                waitForField("Subject", "Lunch")
                waitForField("Cc", "gra")
                waitForField("Write your message", "Thursday works for me.")
            }
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForText("Welcome")
            compose.onNodeWithText("New message").assertDoesNotExist()
        }
    }
}
