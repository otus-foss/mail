package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the compose page says under its panel while its draft isn't in the Drafts folder. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class ComposeNoticeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val drafts = TwoAccountDrafts()
    private lateinit var state: ComposeState

    @Test
    fun aFailedSaveSaysWhyUntilOneWorks() {
        open()
        compose.waitForNode(UNREACHABLE)
        compose.screenshot("compose/notice")
        drafts.failure = null
        compose.runOnIdle { state.edit { it.copy(subject = "Q4 launch plan, again") } }
        compose.waitForNoNode(UNREACHABLE)
    }

    @Test
    fun light() {
        open(ThemeBase.Light)
        compose.waitForNode(UNREACHABLE)
        compose.screenshot("compose/notice_light")
    }

    @Test
    @Config(fontScale = 2f)
    fun largeText() {
        open()
        compose.waitForNode(UNREACHABLE)
        compose.screenshot("compose/notice_large_text")
    }

    private fun open(theme: ThemeBase = ThemeBase.Otus) {
        drafts.failure = DraftFailure.Mail(MailFailure.Unreachable)
        compose.show {
            OtusTheme(palette(theme)) {
                val scope = rememberCoroutineScope()
                state =
                    remember {
                        val services = ComposeServices(drafts, { _, _ -> emptyList() })
                        val request = ComposeRequest.Resume(DRAFT, ComposeRequest.New())
                        ComposeState(services, scope, request, TwoAccountOrigin, saveDelayMillis = 1)
                    }
                ComposeScreen(state, ActionBehavior(), emptyList(), NoExits, TemplatesState()) {}
            }
        }
        compose.runOnIdle { state.edit { it.copy(subject = "Q4 launch plan") } }
    }

    private companion object {
        val UNREACHABLE = hasText("Couldn't reach the server. The draft saves with your next change.")
        val DRAFT =
            Draft(
                "a1",
                from = MailSender("Alex Rivera", "this@companya.example", "a1"),
                to = listOf(MailSender("Grace Hopper", "grace@example.com")),
                body = "Hi Grace,\n\nThursday works for me. I'll bring the numbers for the launch.\n\nAlex",
            )
    }
}
