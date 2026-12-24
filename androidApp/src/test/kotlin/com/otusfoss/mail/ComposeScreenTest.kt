package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.messages.domain.earliestPick
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Clock

/** The compose page against a fake Drafts folder: chips, the bar's context, sending, leaving, and discarding. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class ComposeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val drafts = TwoAccountDrafts()
    private lateinit var exits: RecordingExits
    private val scheduling = NoScheduling(maxDelaySeconds = THIRTY_DAYS)
    private var reminding = false

    private fun open(request: ComposeRequest = ComposeRequest.New()) {
        compose.show {
            OtusTheme {
                // The scope outlives the page, as the app's does, so a save on leaving finishes.
                val scope = rememberCoroutineScope()
                exits = remember { RecordingExits(scope) }
                if (!exits.closed) {
                    val state =
                        remember {
                            ComposeState(
                                ComposeServices(drafts, { _, _ -> emptyList() }, scheduling),
                                scope,
                                request,
                                TwoAccountOrigin,
                                saveDelayMillis = 60_000,
                            )
                        }
                    ComposeScreen(
                        state,
                        ActionBehavior(),
                        listOf("this@companya.example"),
                        exits,
                        TemplatesState(),
                    ) { reminding = true }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun type(
        field: String,
        text: String,
    ) = compose.onNodeWithContentDescription(field).performTextInput(text)

    private fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    @Test
    fun anEmptyMessageStartsWithADisabledSend() {
        open()
        compose.onNodeWithText("New message").assertExists()
        button("Send from this@companya.example. Change").assertExists()
        button("Send").assertIsNotEnabled()
        compose.screenshot("compose/new_empty")
    }

    @Test
    fun typedAddressesBecomeChipsAndTheSendButtonNamesThem() {
        open()
        type("To", "Grace Hopper <grace@example.com>,")
        type("Subject", "Q4 launch plan")
        type("Write your message", "Thursday works for me.")
        button("Send, to Grace Hopper").assertIsEnabled()
        button("To Grace Hopper").assertExists()
        button("Attach").assertIsNotEnabled()
        compose.screenshot("compose/new_filled")

        button("Add Cc").performClick()
        type("Cc", "bob@example.com")
        compose.onNodeWithContentDescription("Cc").performImeAction()
        button("Send, to 2 people").assertIsEnabled()

        button("Back").performClick()
        compose.waitFor { drafts.saved.isNotEmpty() }
        assertTrue(exits.closed)
        val saved = drafts.saved.single()
        assertEquals(listOf(MailSender("Grace Hopper", "grace@example.com")), saved.to)
        assertEquals(listOf(MailSender("", "bob@example.com")), saved.cc)
        assertEquals("Thursday works for me.", saved.body)
    }

    @Test
    fun sendSendsTheDraftAndClosesThePage() {
        open()
        type("To", "ada@example.com")
        type("Subject", "Lunch")
        button("Send, to ada@example.com").performClick()
        compose.waitFor { exits.closed }
        val sent = exits.sent.single()
        assertEquals("Lunch", sent.subject)
        assertEquals("this@companya.example", sent.from?.address)
        assertTrue("A sent draft is not saved again", drafts.saved.isEmpty())
    }

    @Test
    fun aMissingSubjectAsksBeforeSending() {
        open()
        type("To", "ada@example.com,")
        button("Send, to ada@example.com").performClick()
        compose.onNodeWithText("Send without a subject?").assertExists()
        compose.onNode(hasText("Add subject") and hasClickAction()).performClick()
        assertTrue(exits.sent.isEmpty())
        compose.onNodeWithContentDescription("Subject").assertIsFocused()
    }

    @Test
    fun tappingAChipPutsTheCursorBehindItsAddress() {
        open()
        type("To", "ada@example.co,")
        type("Subject", "Lunch")
        button("To ada@example.co").performClick()
        compose.onNodeWithText("ada@example.co").performClick()
        compose.onNodeWithContentDescription("To").assertIsFocused().performTextInput("m")
        button("Send").assertIsNotEnabled()
        compose.onNodeWithContentDescription("To").performImeAction()
        button("Send, to ada@example.com").assertIsEnabled()
    }

    @Test
    fun aNameWithoutAnAddressBlocksSendUntilItIsFinished() {
        open()
        type("To", "ada@example.com,")
        type("To", "grac")
        type("Subject", "Lunch")
        button("Send, to ada@example.com").assertIsNotEnabled()
        val problem = SemanticsMatcher.expectValue(SemanticsProperties.Error, "Finish this address to send")
        compose.onNodeWithContentDescription("To").assert(problem)
        compose.screenshot("compose/unfinished_address")

        type("To", "e@example.com")
        type("Subject", " on Friday")
        button("Send, to 2 people").assertIsEnabled()
        button("To ada and grace").assertExists()
    }

    @Test
    fun theFromPillListsRecentAddressesThenEachAccount() {
        open()
        button("Send from this@companya.example. Change").performClick()
        compose.onNodeWithText("Recent").assertExists()
        compose.onNodeWithText("Rubylabs").assertExists()
        compose.screenshot("compose/from_dropdown")
        compose.onNodeWithText("otus@rubylabs.design").performClick()
        compose.waitForIdle()
        button("Send from otus@rubylabs.design. Change").assertExists()
    }

    @Test
    fun theMoreMenuAddsBccAndDiscards() {
        open()
        button("More options").performClick()
        compose.screenshot("compose/more_options")
        compose.onNodeWithText("Add Bcc").performClick()
        compose.onNodeWithContentDescription("Bcc").assertExists()
        button("More options").performClick()
        compose.onNodeWithText("Remove Bcc").assertExists()
        compose.onNodeWithText("Discard draft").performClick()
        compose.waitForIdle()
        assertTrue(exits.discarded)
    }

    @Test
    fun remindMeWaitsForSomethingWritten() {
        open()
        button("More options").performClick()
        compose.onNodeWithText("Remind me").assertDoesNotExist()
        Espresso.pressBack()
        type("Subject", "Lunch")
        button("More options").performClick()
        compose.screenshot("compose/more_options_written")
        compose.onNodeWithText("Remind me").performClick()
        assertTrue(reminding)
        assertFalse("The draft stays open", exits.closed)
    }

    @Test
    fun scheduleSendPicksATimeThatShowsUntilSendSchedulesIt() {
        open(ComposeRequest.Reply(original, all = false))
        button("More options").performClick()
        compose.onNodeWithText("Schedule send").performClick()
        compose.onNodeWithText("Send later").assertExists()
        compose.onNodeWithText("Pick date and time").assertExists()
        compose.onNodeWithText("Tomorrow morning").performClick()
        compose.waitForIdle()
        assertFalse("Choosing a time does not send", exits.closed)
        compose.onNodeWithText("Scheduled for", substring = true).assertExists()
        compose.onNode(hasText("Change") and hasClickAction()).assertExists()

        compose.onNodeWithText("8:00, Grace", useUnmergedTree = true).assertExists()
        val send =
            SemanticsMatcher("says the date, the time, and who") { node ->
                val spoken =
                    node.config
                        .getOrNull(SemanticsProperties.ContentDescription)
                        ?.single()
                        .orEmpty()
                Regex("Send, \\w+day, .+ \\d{4}, 8:00, to Grace Hopper").matches(spoken)
            }
        compose.onNode(send and hasClickAction()).performClick()
        compose.waitFor { exits.closed }
        assertEquals(8, exits.scheduledAt?.hour)
    }

    @Test
    fun pickingATimeTodayShowsNothingBeforeNow() {
        open()
        button("More options").performClick()
        compose.onNodeWithText("Schedule send").performClick()
        compose.onNodeWithText("Pick date and time").performClick()
        compose.onNode(hasText("Go") and hasClickAction()).performClick()
        compose.onNodeWithText("Choose time").assertExists()
        // The date chooser starts on the first day with a time left, so its first hour is the earliest's.
        // The wheel opens on 08:00 when that is still ahead, so scroll it to its first hour first.
        val earliest = earliestPick(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()))
        compose.onNodeWithContentDescription("Hour choices").performScrollToIndex(0)
        val hours =
            compose
                .onAllNodes(hasParent(hasContentDescription("Hour choices")))
                .fetchSemanticsNodes()
                .mapNotNull {
                    it.config
                        .getOrNull(SemanticsProperties.Text)
                        ?.firstOrNull()
                        ?.text
                        ?.toIntOrNull()
                }
        assertTrue("Hours from ${earliest.hour}: $hours", hours.isNotEmpty() && hours.min() >= earliest.hour)
    }

    @Test
    fun aForwardCarriesItsOriginalBehindAChip() {
        open(ComposeRequest.Forward(original))
        compose.onNodeWithText("Forwarded message").performClick()
        compose.onNodeWithText("Can we meet Thursday?", substring = true).assertExists()
    }

    private val original =
        OriginalMessage(
            accountId = "a1",
            emailId = "m1",
            subject = "Q4 launch plan",
            from = MailSender("Grace Hopper", "grace@example.com"),
            to = listOf(MailSender("Alex Rivera", "this@companya.example")),
            cc = emptyList(),
            sentLabel = "2026-10-11 09:12",
            body = "Can we meet Thursday?",
        )

    private companion object {
        const val THIRTY_DAYS = 30L * 24 * 60 * 60
    }
}
