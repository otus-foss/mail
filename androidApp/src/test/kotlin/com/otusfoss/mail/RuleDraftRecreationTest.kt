package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** An open rule keeps what the user set when the activity is recreated, as after a change to the dark theme. */
@RunWith(RobolectricTestRunner::class)
class RuleDraftRecreationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val server = FakeFolderServer()

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun openSettings(row: String) {
        compose.waitForText("Welcome")
        compose.waitForCall(server, "SieveScript/get")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Folders & rules").performClick()
        val shown = hasText(row) and hasClickAction() and !isSelectable()
        compose.waitForNode(shown)
        compose.onNode(shown).performScrollTo().performClick()
        compose.waitForText("Add rule")
    }

    private fun typedTextSurvives(scenario: ActivityScenario<FakeAppActivity>) {
        tap("Add rule")
        tap("Add action")
        compose.onNode(hasText("Receipts") and hasClickAction()).performClick()
        compose.waitForNode(hasText("File into Receipts"))
        tap("Add condition")
        compose.waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
        scenario.recreate()
        compose.waitForNode(hasSetTextAction() and hasText("grace@example.org"))
        compose.onNode(hasText("Add") and isEnabled()).performClick()
        compose.waitForNode(hasText("From grace@example.org"))
        compose.onNode(hasText("File into Receipts")).assertExists()
    }

    @Test
    fun anUnaddedForwardActionSurvives() {
        launchApp(server.services()).use {
            openSettings("Rules")
            tap("Add rule")
            tap("Add action")
            tap("Forward")
            compose.onNode(hasSetTextAction()).performTextInput("me@example.org")
            it.recreate()
            compose.waitForNode(hasSetTextAction() and hasText("me@example.org"))
        }
    }

    @Test
    fun aNewFoldersColorAndRulesSurvive() {
        launchApp(server.services()).use {
            compose.waitForText("Welcome")
            compose.waitForCall(server, "SieveScript/get")
            compose.onNodeWithContentDescription("Open navigation").performClick()
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Folders & rules").performClick()
            compose.waitForText("Receipts")
            compose.onNode(hasContentDescription("New folder") and hasClickAction()).performClick()
            compose.onNodeWithContentDescription("Name").performTextInput("Travel")
            compose.onNodeWithText("Red").performClick()
            compose.onNodeWithText("Blue").performClick()
            compose.onNodeWithText("Done").performClick()
            compose.waitForNoNode(hasText("Done"))
            compose.onNodeWithText("Add rule").performClick()
            compose.onAllNodes(hasSetTextAction()).onLast().performTextInput("grace")
            compose.onNode(hasText("grace@example.org") and isSelectable()).performClick()
            compose.onNodeWithText("Add").performClick()
            compose.waitForText("From grace@example.org")
            it.recreate()
            compose.waitForText("From grace@example.org")
            compose.onNodeWithText("Blue").assertExists()
        }
    }

    @Test
    fun aDraftOnTheRulesPageSurvives() {
        launchApp(server.services()).use {
            openSettings("Rules")
            typedTextSurvives(it)
        }
    }

    @Test
    fun aDraftOnAFoldersPageSurvivesWhileItsFolderLoadsAgain() {
        launchApp(server.services()).use {
            openSettings("Receipts")
            tap("Add rule")
            compose.waitForNode(hasText("File into Receipts"))
            tap("Add condition")
            compose.waitForNode(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
            it.recreate()
            compose.waitForNode(hasSetTextAction() and hasText("grace@example.org"))
        }
    }
}
