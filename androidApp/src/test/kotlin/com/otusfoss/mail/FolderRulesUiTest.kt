package com.otusfoss.mail

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.presentation.RuleKind
import com.otusfoss.mail.feature.folders.presentation.RuleSheetActions
import com.otusfoss.mail.feature.folders.presentation.RuleSheetDraft
import com.otusfoss.mail.feature.folders.presentation.components.AddRuleSheet
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Adding, editing, and deleting a folder's rules, and starting one from an open message. */
@RunWith(RobolectricTestRunner::class)
class FolderRulesUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    private fun start() {
        compose.show { App(services = server.services(), behaviorState = MailBehaviorState()) }
        // Suggestions come from loaded mail, and the Rules row from the loaded script.
        compose.waitForText("Welcome")
        compose.waitForCall(server, "SieveScript/get")
    }

    private fun openReceipts() = openFolder("Receipts")

    private fun openFolder(name: String) {
        start()
        compose.openSettings("Folders & rules")
        val row = hasText(name) and hasClickAction() and !isSelectable()
        compose.waitForNode(row)
        compose.onNode(row).performClick()
        compose.waitForText("Add rule")
    }

    /** Starts with the old "Otus Mail" script holding one rule for Receipts. */
    private fun seedRule(condition: String) {
        server.script = """# otus-rules-v1 {"rules":[{"id":"1","conditions":[$condition],"folder":"r"}]}"""
        server.scriptActive = true
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun waitForSave(done: (script: String) -> Boolean) {
        compose.waitForCall(server, "SieveScript/set")
        compose.waitFor { done(server.script.orEmpty()) }
    }

    @Test
    fun addRuleStartsWithFilingIntoTheFolder() {
        openReceipts()
        tap("Add rule")
        compose.waitForNode(hasText("File into Receipts"))
        compose.onNodeWithText("Add").assertIsNotEnabled()
        tap("Add condition")
        compose.waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
        compose.onNode(hasText("Add") and isEnabled()).performClick()
        compose.waitForNode(hasText("From grace@example.org"))
        compose.waitForNode(hasText("Add") and isEnabled())
        compose.onNode(hasText("Add") and isEnabled()).performClick()
        waitForSave { "grace@example.org" in it && "\"r\"" in it }
        compose.waitForNode(hasText("grace@example.org") and hasClickAction())
    }

    @Test
    fun aFoldersRuleOpensInTheEditorAndCanBeDeleted() {
        seedRule("""{"field":"from","operator":"is","value":"grace@example.org"}""")
        openReceipts()
        compose.waitForText("grace@example.org")
        tap("grace@example.org")
        compose.waitForNode(hasContentDescription("Delete"))
        compose.onNodeWithContentDescription("Delete").performClick()
        waitForSave { "grace@example.org" !in it }
        compose.waitForNoNode(hasText("grace@example.org"))
    }

    @Test
    fun aBroaderRuleMovesNothingUntilItsOwnMailIsCounted() {
        var moving: Boolean? = null
        val actions =
            RuleSheetActions(
                existingCount = { rule ->
                    if ((rule.conditions.single() as RuleCondition.Text).value ==
                        "Invoice 321"
                    ) {
                        1
                    } else {
                        awaitCancellation()
                    }
                },
                onSave = { _, move -> moving = move },
                onDismiss = {},
            )
        val draft = RuleSheetDraft(RuleKind.Subject, "Invoice 321")
        compose.show { OtusTheme { AddRuleSheet("Receipts", draft, emptyList(), actions) } }
        compose.waitForText("Move the 1 that is already here")
        compose.onNode(hasSetTextAction()).performTextReplacement("Invoice")
        compose.onNodeWithText("Add").performClick()
        compose.waitFor { moving != null }
        assertEquals(false, moving)
    }

    @Test
    fun ruleForSenderPicksAFolderAndMovesTheMailAlreadyThere() {
        server.olderMail += "o1"
        start()
        compose.onNodeWithText("Welcome").performClick()
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("Rule for sender").performScrollTo().performClick()
        compose.onNodeWithText("Sort mail from Grace Hopper into").assertExists()
        compose.onNode(hasText("Receipts") and isSelectable()).performClick()
        compose.onNodeWithText("Sort into Receipts").assertExists()
        compose.onNode(hasText("grace@example.org") and isSelectable()).assertIsSelected()
        compose.waitForText("Move the 1 that is already here")
        compose.onNode(hasText("Add") and isEnabled()).performClick()
        waitForSave { "grace@example.org" in it }
        compose.waitForCall(server, "Email/set", "\"mailboxIds/r\":true")
    }
}
