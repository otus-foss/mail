package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.minutes

/** Write with a hardware keyboard or a screen reader, and left open while the day changes. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h924dp-xxhdpi")
class ComposeAccessTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var state: ComposeState
    private lateinit var exits: RecordingExits
    private var now = LocalDateTime(2026, 12, 31, 23, 59).toInstant(TimeZone.currentSystemDefault())
    private val clock = MailClock(time = { now })

    private fun open(
        request: ComposeRequest = ComposeRequest.New(),
        services: ComposeServices =
            ComposeServices(TwoAccountDrafts(), people, NoScheduling(maxDelaySeconds = 2 * 24 * 60 * 60)),
    ) {
        compose.show {
            OtusTheme {
                CompositionLocalProvider(LocalMailClock provides clock) {
                    val scope = rememberCoroutineScope()
                    exits = remember { RecordingExits(scope) }
                    state =
                        remember {
                            ComposeState(services, scope, request, TwoAccountOrigin, saveDelayMillis = 60_000)
                        }
                    ComposeScreen(state, ActionBehavior(), emptyList(), exits, TemplatesState()) {}
                }
            }
        }
        compose.waitForIdle()
    }

    private val people: AddressBook
        get() =
            AddressBook { _, _ ->
                listOf("Birgit Kern", "Birte Lang").map {
                    MailSender(it, "${it.lowercase().replace(' ', '.')}@example.org")
                }
            }

    @Test
    fun arrowKeysAndEnterPickTheSecondSuggestion() {
        open()
        val to = compose.onNodeWithContentDescription("To")
        to.performTextInput("bir")
        compose.waitForText("Birte Lang")
        to.performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.Enter)
        }
        compose.waitForIdle()
        assertEquals(listOf("birte.lang@example.org"), state.draft.to.map { it.address })
    }

    @Test
    fun aFailedUploadIsReadOutWhileTheKeyboardIsUp() {
        val draft = Draft("a1", attachments = listOf(DraftAttachment("f", "Budget.xlsx", "application/x", 3)))
        val file = PickedFile("Budget.xlsx", "application/x", 3) { ByteArray(3) }
        val uploads = AttachmentUploads { _, _, _ -> Result.failure(UploadException(UploadFailure.Failed)) }
        open(
            ComposeRequest.Resume(draft, ComposeRequest.New(), mapOf("f" to file)),
            ComposeServices(TwoAccountDrafts(), people, uploads = uploads),
        )
        compose.withKeyboard()
        val announced =
            hasContentDescription("Budget.xlsx couldn't upload. Retry") and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        compose.waitForNode(announced)
    }

    @Test
    fun theOnlyAddressLeftCanReplaceOneThatIsGone() {
        val draft = Draft("a2", from = MailSender("Alex", "gone@rubylabs.design", "a2"))
        val oneAddress =
            object : DraftRepository by TwoAccountDrafts() {
                override suspend fun identities(accountId: String) =
                    TwoAccountDrafts().identities(accountId).takeIf { accountId == "a2" }.orEmpty()
            }
        open(
            ComposeRequest.Resume(draft, ComposeRequest.New("a2"), asSaved = true),
            ComposeServices(oneAddress, people),
        )
        compose.onNodeWithContentDescription("Send from gone@rubylabs.design. Change").performClick()
        compose.onNodeWithText("otus@rubylabs.design").performClick()
        compose.waitForIdle()
        assertEquals("otus@rubylabs.design", state.draft.from?.address)
    }

    @Test
    fun tomorrowInASendLaterSheetLeftOpenOverMidnightIsTheNewDaysTomorrow() {
        open()
        compose.onNodeWithContentDescription("To").performTextInput("ada@example.com,")
        compose.onNodeWithContentDescription("Subject").performTextInput("Lunch")
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Schedule send").performClick()
        compose.onNodeWithText("Tomorrow morning").assertExists()
        compose.runOnIdle {
            now += 2.minutes
            clock.read()
        }
        compose.onNode(hasText("Tomorrow morning")).performClick()
        compose.waitForIdle()
        assertEquals(LocalDateTime(2027, 1, 2, 8, 0), state.sendAt)
    }
}
