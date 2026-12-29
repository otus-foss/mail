package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Write keeps everything in it through a turn of the phone, a recreated activity, and the user leaving Mail. */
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

    @Test
    fun typingStaysInTheBodyThroughATurn() {
        val services = FakeFolderServer().services()
        launchTurnableApp(services).use { mail ->
            compose.waitForText("Welcome")
            services.requests.compose(ComposeRequest.New())
            compose.waitForText("New message")
            type("Write your message", "Thursday ")
            RuntimeEnvironment.setQualifiers("+land")
            // A recreated activity still needs its window attached.
            mail.configurationChange().visible()
            compose.waitForIdle()
            compose.onNode(isFocused()).performTextInput("works")
            waitForField("Write your message", "Thursday works")
        }
    }

    @Test
    fun pausingMailSavesAtOnceAndKeepsOneCopy() {
        val server = FakeFolderServer()
        server.folders += """{"id": "dr", "name": "Drafts", "role": "drafts"}"""
        val services = server.services()

        fun saves() = server.calls.filter { "Email/set" in it }
        launchApp(services).use { app ->
            // Android pauses an activity first, about a second before it stops it.
            fun leave() = app.moveToState(Lifecycle.State.STARTED)

            fun comeBack() = app.moveToState(Lifecycle.State.RESUMED)
            compose.waitForText("Welcome")
            services.requests.compose(ComposeRequest.New())
            compose.waitForText("New message")
            leave()
            compose.waitForIdle()
            comeBack()
            type("Subject", "Lunch")
            assertEquals("No empty draft, and nothing is saved before Mail is left", 0, saves().size)

            leave()
            compose.waitForCall(server, "Email/set", "Lunch")

            comeBack()
            leave()
            compose.waitForIdle()
            assertEquals("Nothing new, so nothing is sent", 1, saves().size)

            comeBack()
            type("Write your message", "Thursday?")
            // The body reaches the draft a frame after it is typed.
            compose.waitForIdle()
            leave()
            // The newer copy takes the first one's place.
            compose.waitForCall(server, "Email/set", "Thursday?")
            compose.waitForCall(server, "Email/set", "\"destroy\":[\"draft1\"]")
        }
    }
}
