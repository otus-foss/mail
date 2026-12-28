package com.otusfoss.mail

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.app.MailPickers
import com.otusfoss.mail.core.files.PickedFile
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The filters and sheets that open over Contacts, over [FakeContactBooks]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ContactsSheetsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer().apply { contacts = FakeContactBooks(studio = listOf(JORDAN)) }

    @Test
    fun theFiltersListEveryBookByAccount() {
        compose.openContacts(server)
        compose.onNodeWithContentDescription("Open filters").performClick()
        compose.waitForText("Shared by Jordan")
        compose.screenshot("contacts/filters")
        compose.onNode(hasText("Studio") and isToggleable()).performClick()
        compose.screenshot("contacts/filters_studio")
        compose.onNodeWithContentDescription("Close filters").performClick()
        compose.waitForText("Jordan shares Studio with you")
        compose.screenshot("contacts/shared_book")
    }

    @Test
    fun theFiltersInLight() {
        compose.openContacts(server, theme = ThemeBase.Light)
        compose.onNodeWithContentDescription("Open filters").performClick()
        compose.waitForText("Shared by Jordan")
        compose.screenshot("contacts/filters_light")
    }

    @Test
    fun aDuplicateOpensTheMergeSheet() {
        openWithDuplicate(ThemeBase.Otus)
        compose.screenshot("contacts/duplicate")
        compose.onNodeWithText("Review").performClick()
        compose.waitForText("Same person?")
        compose.screenshot("contacts/merge")
    }

    @Test
    fun theMergeSheetInLight() {
        openWithDuplicate(ThemeBase.Light)
        compose.onNodeWithText("Review").performClick()
        compose.waitForText("Same person?")
        compose.screenshot("contacts/merge_light")
    }

    @Test
    fun peopleWithOnlyNumbersCanMerge() {
        val phone = """"phones": {"p1": {"number": "+1 202 555 0147"}}"""
        val cards = listOf("Grace Hopper", "Alan Turing").map { FakeContactBooks.card(it.take(1), it, fields = phone) }
        server.contacts = FakeContactBooks(cards.toMutableList())
        compose.openContacts(server)
        compose.onNode(hasText("Grace Hopper") and hasClickAction()).performTouchInput { longClick() }
        compose.onNode(hasText("Alan Turing") and hasClickAction()).performClick()
        compose.chooseOption("Merge into one")
        compose.waitForText("Show as one")
        compose.onNode(hasText("Merge") and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun aNewGroupAsksForItsName() {
        compose.openContacts(server)
        compose.chooseOption("New group")
        compose.waitForText("Create")
        compose.screenshot("contacts/new_group")
    }

    @Test
    fun peopleToAddToAGroupAreChecked() {
        compose.openContacts(server)
        compose.onNode(hasText("Compiler team") and hasClickAction()).performClick()
        compose.waitForText("Barbara Liskov")
        compose.chooseOption("Add people")
        compose.waitForText("Search people")
        compose.onNode(hasText("Alan Turing") and isToggleable()).performClick()
        compose.onNode(hasText("Charles Babbage") and isToggleable()).performClick()
        compose.waitForText("Add 2")
        compose.screenshot("contacts/add_people")
    }

    @Test
    fun theLabelsInUse() {
        compose.openContacts(server)
        compose.openGracesEditor()
        compose.onNodeWithContentDescription("Email 1 label: Work. Change").performClick()
        compose.onNodeWithText("Manage labels").performClick()
        compose.waitForText("On 1 card")
        compose.screenshot("contacts/labels")
    }

    @Test
    fun aFileToImportShowsItsBookAndCards() {
        val file = PickedFile("contacts.vcf", "text/vcard", IMPORTED.length.toLong()) { IMPORTED.encodeToByteArray() }
        val pickers = MailPickers(attachmentFiles = { listOf(file) }, savedFiles = ScreenFiles())
        compose.openContacts(server, pickers = pickers)
        compose.chooseOption("Import from a file")
        compose.waitForText("Import contacts")
        compose.screenshot("contacts/import")
    }

    /** Opens Contacts with a second card for Grace's work address, in the Personal book. */
    private fun openWithDuplicate(theme: ThemeBase) {
        val again =
            FakeContactBooks.card(
                "again",
                "Grace B. Hopper",
                fields = """"emails": {"e1": {"address": "grace@navy.example"}}""",
            )
        server.contacts = FakeContactBooks((FakeContactBooks.demoCards() + again).toMutableList())
        compose.openContacts(server, waitFor = "Review", theme = theme)
    }

    private companion object {
        val JORDAN =
            FakeContactBooks.card(
                "jordan",
                "Jordan Lee",
                "s",
                """"emails": {"e1": {"address": "jordan@studio.example"}},
                "phones": {"p1": {"number": "+1 202 555 0163", "label": "Front desk"}}""",
            )
        val IMPORTED =
            """
            BEGIN:VCARD
            VERSION:4.0
            FN:Radia Perlman
            EMAIL:radia@example.net
            END:VCARD
            BEGIN:VCARD
            VERSION:4.0
            FN:Alan Turing
            EMAIL:alan@bletchley.example
            END:VCARD
            """.trimIndent()
    }
}
