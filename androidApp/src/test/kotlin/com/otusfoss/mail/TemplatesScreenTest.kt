package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.TemplateEditorState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import com.otusfoss.mail.feature.compose.presentation.screens.TemplateEditorScreen
import com.otusfoss.mail.feature.compose.presentation.screens.TemplatesScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val HOURS =
    "We're open Monday to Friday, 9:00 to 17:00, and on Saturday until noon. " +
        "You can drop by without an appointment."

private fun template(
    id: String,
    name: String,
    text: String,
) = MailTemplate(id, name, "<p>$text</p>", text)

private val THREE =
    listOf(
        template("1", "Opening hours", HOURS),
        template("2", "Quote on its way", "Thanks for asking. You'll have the quote by the end of the week."),
        template("3", "Refund", "Your refund is on its way. It takes up to five days to arrive."),
    )

/** Templates in Write, their list in Settings, and their editor, as the design draws them. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class TemplatesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val saved = InMemoryStringMapStore()

    private fun templates(list: List<MailTemplate> = THREE) =
        TemplatesState(DeviceStore(saved, TemplateStore)).apply { list.forEach { save(it) } }

    private fun show(
        theme: ThemeBase = ThemeBase.Otus,
        content: @Composable () -> Unit,
    ) {
        compose.show { OtusTheme(ThemeChoice(theme).palette) { content() } }
        compose.waitForIdle()
    }

    private fun showWrite(
        templates: TemplatesState,
        theme: ThemeBase = ThemeBase.Otus,
        written: String = "Hi Ruby,",
    ) = show(theme) {
        val scope = rememberCoroutineScope()
        val state =
            remember {
                ComposeState(
                    ComposeServices(TwoAccountDrafts(), { _, _ -> emptyList() }, NoScheduling(maxDelaySeconds = 600)),
                    scope,
                    reply(written),
                    TwoAccountOrigin,
                    saveDelayMillis = 60_000,
                )
            }
        ComposeScreen(state, ActionBehavior(), listOf("this@companya.example"), NoExits, templates) {}
    }

    private fun openTemplates() {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Templates").performClick()
        compose.waitForIdle()
    }

    @Test
    fun theMenuListsTemplatesUnderScheduleSend() {
        showWrite(templates())
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Templates").assertExists()
        compose.screenshot("templates/write_menu")
    }

    @Test
    fun aTapInsertsTheTemplateAfterWhatIsWritten() {
        showWrite(templates())
        openTemplates()
        compose.screenshot("templates/sheet")
        compose.onNodeWithText("Opening hours").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hi Ruby,", substring = true).assertExists()
        compose.onNodeWithText("without an appointment.", substring = true).assertExists()
        compose.screenshot("templates/write_inserted")
    }

    @Test
    fun aTapInsertsTheTemplateAfterASelectedWord() {
        showWrite(templates(), written = "Greetings from Zurich")
        val text = compose.onNode(hasText("Greetings from Zurich") and hasSetTextAction())
        text.performClick()
        text.performTextInputSelection(TextRange(15, 21))
        openTemplates()
        compose.onNodeWithText("Opening hours").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Greetings from Zurich", substring = true).assertExists()
    }

    @Test
    fun theSheetInLightTheme() {
        showWrite(templates(), ThemeBase.Light)
        openTemplates()
        compose.screenshot("templates/sheet_light")
    }

    @Test
    fun theSheetInBlackTheme() {
        showWrite(templates(), ThemeBase.Black)
        openTemplates()
        compose.screenshot("templates/sheet_black")
    }

    @Test
    fun theEmptySheetSaysWhatTemplatesAreFor() {
        showWrite(templates(emptyList()))
        openTemplates()
        compose.screenshot("templates/sheet_empty")
    }

    @Test
    fun theTextIsSavedUnderANameThatIsNotTaken() {
        val state = templates(emptyList())
        showWrite(state, written = HOURS)
        openTemplates()
        compose.onNodeWithText("Save this text as a template").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Save")).assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasContentDescription("Name")).performTextReplacement("Opening hours")
        compose.screenshot("templates/save_sheet")
        compose.onNode(hasText("Save")).assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(listOf("Opening hours" to HOURS), state.templates.map { it.name to it.text })
    }

    @Test
    fun aTakenNameCannotBeSaved() {
        showWrite(templates(), written = HOURS)
        openTemplates()
        compose.onNodeWithText("Save this text as a template").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasContentDescription("Name")).performTextReplacement("Refund")
        compose.onNodeWithText("A template named Refund already exists.").assertExists()
        compose.onNode(hasText("Save")).assertIsNotEnabled()
        compose.screenshot("templates/save_sheet_taken")
    }

    @Config(qualifiers = "w412dp-h892dp-xxhdpi")
    @Test
    fun settingsListsEachTemplateWithTheStartOfItsText() {
        show { TemplatesScreen(THREE, onBack = {}, onAdd = {}, onEdit = {}) }
        compose.onNodeWithText("Quote on its way").assertExists()
        compose.screenshot("templates/settings_list")
    }

    @Config(qualifiers = "w412dp-h892dp-xxhdpi")
    @Test
    fun settingsWithoutTemplatesSaysHowToStart() {
        show { TemplatesScreen(emptyList(), onBack = {}, onAdd = {}, onEdit = {}) }
        compose.onNodeWithText("No templates yet").assertExists()
        compose.screenshot("templates/settings_empty")
    }

    @Config(qualifiers = "w412dp-h892dp-xxhdpi")
    @Test
    fun aDeletedTemplateCanBeBroughtBack() {
        val state = templates()
        val toasts = ToastState()
        val undo = checkNotNull(state.delete("1"))
        toasts.show(ToastMessage("Template deleted", UiAction("Undo") { undo() }))
        // A toast leaves on its own timer, which an advancing clock would run out before the shot.
        compose.mainClock.autoAdvance = false
        show {
            Box(Modifier.fillMaxSize()) {
                TemplatesScreen(state.templates, onBack = {}, onAdd = {}, onEdit = {})
                ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.screenshot("templates/settings_deleted")
        compose.onNodeWithText("Undo").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(THREE, state.templates)
    }

    @Config(qualifiers = "w412dp-h892dp-xxhdpi")
    @Test
    fun theEditorShowsTheNameAndText() = editor("templates/editor", ThemeBase.Otus)

    @Config(qualifiers = "w412dp-h892dp-xxhdpi")
    @Test
    fun theEditorInLightTheme() = editor("templates/editor_light", ThemeBase.Light)

    private fun editor(
        name: String,
        theme: ThemeBase,
    ) {
        val state = templates()
        show(theme) {
            TemplateEditorScreen(remember { TemplateEditorState(state, "1") }, onBack = {}, onDeleted = {})
        }
        compose.onNodeWithContentDescription("Delete template").assertExists()
        compose.screenshot(name)
    }

    @Test
    fun aLinkAsksForItsAddressFirst() {
        val state = templates()
        show { TemplateEditorScreen(remember { TemplateEditorState(state, "1") }, onBack = {}, onDeleted = {}) }
        compose.onNodeWithContentDescription("Text").performClick()
        compose.withKeyboard()
        compose.onNodeWithContentDescription("Link").performScrollTo().performClick()
        compose
            .onNodeWithContentDescription(
                "Web address",
            ).assertIsFocused()
            .performTextReplacement("example.org/plans")
        compose.screenshot("compose/add_link")
    }

    private fun reply(written: String) =
        ComposeRequest.Resume(
            Draft(
                accountId = "a1",
                from = MailSender("Alex Rivera", "this@companya.example", "a1"),
                to = listOf(MailSender("Ruby Stein", "ruby@example.org", "a1")),
                subject = "Re: When are you open?",
                body = written,
                html = "<p>$written</p>",
            ),
            ComposeRequest.Reply(
                OriginalMessage(
                    accountId = "a1",
                    emailId = "m1",
                    subject = "When are you open?",
                    from = MailSender("Ruby Stein", "ruby@example.org", "a1"),
                    to = listOf(MailSender("Alex Rivera", "this@companya.example", "a1")),
                    cc = emptyList(),
                    sentLabel = "2026-10-11 09:12",
                    body = "",
                ),
                all = false,
            ),
        )
}
