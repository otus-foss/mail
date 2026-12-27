package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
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
}
