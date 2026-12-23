package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A forward with the original's files: a long name, an invitation, an attached mail, and an image. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class ComposeForwardScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theOriginalsFilesAreChipsThatCanBeRemoved() {
        open(ThemeBase.Otus)
        compose.onNodeWithText("Attachment").assertExists()
        compose.screenshot("compose/forward")
        compose.onNodeWithContentDescription("Remove whiteboard.jpg").performClick()
        compose.onNodeWithText("whiteboard.jpg").assertDoesNotExist()
        compose.onNodeWithText("invite.ics").assertExists()
    }

    @Test
    fun inTheLightTheme() = shot(ThemeBase.Light, "compose/forward_light")

    @Test
    fun inTheBlackTheme() = shot(ThemeBase.Black, "compose/forward_black")

    private fun shot(
        theme: ThemeBase,
        name: String,
    ) {
        open(theme)
        compose.screenshot(name)
    }

    private fun open(theme: ThemeBase) {
        compose.show {
            OtusTheme(ThemeChoice(theme).palette) {
                val scope = rememberCoroutineScope()
                val state =
                    remember {
                        ComposeState(
                            ComposeServices(OneIdentity, { _, _ -> emptyList() }),
                            scope,
                            ComposeRequest.Forward(ORIGINAL, FILES),
                            ComposeOrigin("a1", listOf(ComposeAccount("a1", "Work")), emptyList()),
                            saveDelayMillis = 60_000,
                        )
                    }
                ComposeScreen(state, ActionBehavior(), emptyList(), NoExits, TemplatesState()) {}
            }
        }
        compose.waitForIdle()
    }

    private object OneIdentity : DraftRepository {
        override suspend fun identities(accountId: String) =
            listOf(SendIdentity("i1", MailSender("Alex Doe", "alex@example.org", accountId)))

        override suspend fun save(draft: Draft) = Result.success("d1")

        override suspend fun discard(
            accountId: String,
            emailId: String,
        ) = Result.success(Unit)
    }

    private companion object {
        val ORIGINAL =
            OriginalMessage(
                accountId = "a1",
                emailId = "m1",
                subject = "Q4 launch plan",
                from = MailSender("Grace Hopper", "grace@example.org"),
                to = listOf(MailSender("Alex Doe", "alex@example.org")),
                cc = emptyList(),
                sentLabel = "2026-10-12 09:14",
                body = "Let's lock it in on Thursday at 10.",
            )

        val FILES =
            listOf(
                MailAttachment("Q4-plan-v3.pdf", "application/pdf", 245_760, "b1"),
                MailAttachment("Quarterly-report-final-with-appendices.pdf", "application/pdf", 1_992_294, "b2"),
                MailAttachment("invite.ics", "text/calendar", 2_048, "b3"),
                MailAttachment("", "message/rfc822", 18_432, "b4"),
                MailAttachment("whiteboard.jpg", "image/jpeg", 1_902_009, "b5"),
            )
    }
}
