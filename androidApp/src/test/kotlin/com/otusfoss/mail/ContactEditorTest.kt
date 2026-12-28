package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the contact editor keeps and sends, over [FakeContactBooks]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ContactEditorTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val books = FakeContactBooks()
    private val server = FakeFolderServer().apply { contacts = books }

    @Test
    fun aNumberAddedElsewhereSurvivesAnEditOfTheNote() {
        launchApp(server.services()).use {
            openGracesPage()
            val numbers = """"phones": {"""
            books.cards[0] = books.cards[0].replace(numbers, """$numbers"p9": {"number": "+41 44 555 01 99"}, """)
            val reads = cardReads()
            openEditor()
            compose.waitFor { cardReads() > reads }
            compose.settlePages()
            val note = hasText("Met at the compiler workshop.") and hasSetTextAction()
            compose.onNode(note).performScrollTo().performTextInput("PS. ")
            // The bar's button names the book too, and the book's own button covers its middle.
            val save = hasContentDescription("Save, Save to", substring = true) and hasClickAction()
            compose.waitForNode(save)
            compose.onNode(save).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitFor { books.updates.isNotEmpty() }
            val changed =
                books.updates
                    .single()
                    .getValue("grace")
                    .jsonObject.keys
            assertEquals(setOf("notes/n1"), changed)
        }
    }

    @Test
    fun whatIsTypedStaysWhenTheScreenIsRecreated() {
        launchApp(server.services()).use { activity ->
            openGracesPage()
            openEditor()
            compose.onNode(hasText("Grace Hopper") and hasSetTextAction()).performTextInput("Brewster ")
            activity.recreate()
            compose.waitForText("Edit contact")
            compose.settlePages()
            compose.onNode(hasText("Brewster ", substring = true) and hasSetTextAction()).assertExists()
        }
    }

    @Test
    fun aLabelDeletedWhileAddingAnotherStaysDeleted() {
        launchApp(server.services()).use {
            openGracesPage()
            openEditor()
            compose.settlePages()
            manageLabels("Email 1")
            addLabel("Volunteer")
            manageLabels("Email 2")
            tap(hasContentDescription("Delete Volunteer"))
            tap(hasText("Delete") and hasClickAction())
            addLabel("Billing")
            compose.waitForNode(hasContentDescription("Email 2 label: Billing", substring = true))
            compose.onNode(hasContentDescription("label: Volunteer", substring = true)).assertDoesNotExist()
        }
    }

    private fun manageLabels(field: String) {
        tap(hasContentDescription("$field label:", substring = true))
        tap(hasText("Manage labels"))
    }

    private fun addLabel(name: String) {
        tap(hasText("New label"))
        compose.waitForText("Custom label")
        compose.onNode(hasSetTextAction() and isFocused()).performTextInput(name)
        tap(hasText("Use") and hasClickAction())
        compose.settlePages()
    }

    private fun tap(node: SemanticsMatcher) {
        compose.waitForNode(node)
        compose.onNode(node).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun cardReads() = server.calls.count { "ContactCard/get" in it }

    private fun openGracesPage() {
        compose.waitForText("Welcome")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithText("Contacts", useUnmergedTree = true).performClick()
        compose.waitForText("Grace Hopper")
        compose.onNode(hasSetTextAction()).performTextInput("Grace")
        compose.onNode(hasText("Grace Hopper") and hasClickAction()).performClick()
        compose.waitForText("grace@home.example")
        compose.settlePages()
    }

    private fun openEditor() {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForText("Edit")
        compose.onNodeWithText("Edit").performClick()
        compose.waitForText("Edit contact")
    }
}
