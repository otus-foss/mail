package com.otusfoss.mail

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Building, changing, and deleting a rule on Settings › Rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RuleEditorUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    private fun openRules() {
        compose.runOnUiThread {
            compose.activity.setContent { App(services = server.services(), behaviorState = MailBehaviorState()) }
        }
        compose.waitForText("Welcome")
        compose.waitForCall(server, "SieveScript/get")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Folders & rules").performClick()
        compose.onNodeWithText("Rules").performScrollTo().performClick()
        compose.waitForText("Add rule")
    }

    /** Starts with one rule that files mail from Grace about invoices into Receipts. */
    private fun seedRule() {
        server.script = """# otus-rules-v1 {"rules":[{"id":"1","conditions":[$FROM_GRACE,$INVOICES],"folder":"r"}]}"""
        server.scriptActive = true
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction() and isEnabled()).performClick()

    private fun tapIcon(label: String) = compose.onNodeWithContentDescription(label).performClick()

    private fun waitForSave(done: (script: String) -> Boolean) {
        compose.waitForCall(server, "SieveScript/set")
        compose.waitFor { done(server.script.orEmpty()) }
    }

    @Test
    fun aRuleIsBuiltFromATypedConditionAndATappedFolder() {
        openRules()
        tap("Add rule")
        tap("Add condition")
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        tap("Subject")
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertIsFocused().performTextInput("invoice")
        tapIcon("Contains")
        tap("Doesn't contain")
        tap("Add")
        compose.waitForText("Subject doesn't contain invoice")

        tap("Add action")
        tap("Receipts")
        compose.waitForNode(hasText("File into Receipts"))
        tap("Add")
        waitForSave { "invoice" in it && "fileinto" in it && "not header" in it }
        compose.waitForNode(hasText("If") and hasText("Then"))
    }

    @Test
    fun markReadIsAddedWithItsTap() {
        openRules()
        tap("Add rule")
        tap("Add action")
        tap("Mark read")
        compose.waitForNode(hasText("Mark read") and hasClickAction())
        compose.onNodeWithText("Add condition").assertExists()
    }

    @Test
    fun removingAPartTakesItOutOfTheRule() {
        seedRule()
        openRules()
        compose.waitForText("invoice")
        tap("If")
        tap("Subject contains invoice")
        tapIcon("Remove")
        compose.waitFor { compose.onAllNodes(hasText("Subject contains invoice")).fetchSemanticsNodes().isEmpty() }
        tap("Save")
        waitForSave { "grace@example.org" in it && "invoice" !in it }
    }

    @Test
    fun deletingARuleFreesThePageAtOnce() {
        seedRule()
        openRules()
        compose.waitForText("invoice")
        tap("If")
        tapIcon("Delete")
        waitForSave { "grace@example.org" !in it }
        compose.waitFor { compose.onAllNodes(hasText("invoice")).fetchSemanticsNodes().isEmpty() }
        assertFalse(compose.onAllNodes(hasText("Try again", substring = true)).fetchSemanticsNodes().isNotEmpty())
        tap("Add rule")
        assertTrue(compose.onAllNodes(hasText("Add")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun undoBringsADeletedRuleBack() {
        seedRule()
        openRules()
        compose.waitForText("invoice")
        tap("If")
        compose.waitForNode(hasContentDescription("Delete"))
        // The toast closes on its timer, which an idle wait would run out.
        compose.mainClock.autoAdvance = false
        tapIcon("Delete")
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText("Rule deleted")).fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse("grace@example.org" in server.script.orEmpty())
        compose.mainClock.advanceTimeBy(TOAST_SLIDE_MILLIS)
        compose.screenshot("rules/deleted")
        tap("Undo")
        compose.mainClock.autoAdvance = true
        compose.waitFor { "grace@example.org" in server.script.orEmpty() }
        compose.waitForText("invoice")
    }

    @Test
    fun aNewRuleOffersToMoveTheMailAlreadyHere() {
        server.olderMail += "o1"
        openRules()
        tap("Add rule")
        tap("Add action")
        tap("Receipts")
        compose.waitForNode(hasText("File into Receipts"))
        tap("Add condition")
        compose.waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
        tap("Add")
        compose.waitForText("Move the 1 that is already here")
        compose.screenshot("rules/move_existing")
        tap("Add")
        waitForSave { "grace@example.org" in it }
        compose.waitForCall(server, "Email/set", "\"mailboxIds/r\":true")
    }

    @Test
    fun aTypedAddressOffersItsWholeDomain() {
        openRules()
        tap("Add rule")
        tap("Add condition")
        compose.waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
        compose.waitForText("Anyone at @example.org")
        compose.screenshot("rules/anyone_at")
        tap("Anyone at @example.org")
        compose.waitForNode(hasSetTextAction() and hasText("@example.org"))
        tap("Add")
        compose.waitForNode(hasText("From anyone at @example.org"))
    }

    @Test
    fun aRefusedSaveOpensTheDraftAgain() {
        openRules()
        tap("Add rule")
        tap("Add action")
        tap("Receipts")
        compose.waitForNode(hasText("File into Receipts"))
        tap("Add condition")
        compose.waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
        tap("Add")
        compose.waitForNode(hasText("From grace@example.org"))
        server.refuseScripts = true
        tap("Add")
        compose.waitForNode(hasText("The server refused these rules", substring = true) and hasAnyAncestor(isDialog()))
        compose.onNode(hasText("From grace@example.org")).assertExists()
        compose.screenshot("rules/refused")
    }

    private companion object {
        const val TOAST_SLIDE_MILLIS = 1_000L
        const val FROM_GRACE = """{"field":"from","operator":"is","value":"grace@example.org"}"""
        const val INVOICES = """{"field":"subject","operator":"contains","value":"invoice"}"""
    }
}
