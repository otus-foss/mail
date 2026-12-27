package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CodeGroupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun delivery(
        minute: String,
        code: String,
    ) = ReadViewFixtures.digest.copy(
        id = minute,
        emailId = minute,
        sender = MailSender("Birken Bank", "login@birken.example", brandDomain = "birken.example"),
        subject = "Your verification code is $code",
        body = "Use this code to sign in to Birken Bank.\n\n$code",
        preview = "Use this code to sign in to Birken Bank.",
        arrived = Instant.parse("2026-10-31T14:$minute:00Z"),
        received = ReceivedAt(PinnedToday.toString(), "14:$minute"),
    )

    @Test
    fun repeatedCodeInDarkMode() = checkInbox(ThemeBase.Black)

    @Test
    fun repeatedCodeInLightMode() = checkInbox(ThemeBase.Light)

    private fun checkInbox(theme: ThemeBase) {
        val newest = delivery("24", "482913")
        val messages = listOf(newest, delivery("23", "482913"), delivery("21", "190644"))
        val read =
            ReadViewFixtures.read(emptyList()) {
                loadContent = { flowOf(MessageContent(it.body, false, null, signInCode = SignInCode("482913"))) }
            }
        val context =
            inboxContext {
                readView =
                    ReadView { page ->
                        MessageScreen(page.message, ReadViewFixtures.actions(), read, page.close)
                    }
            }
        compose.show {
            CompositionLocalProvider(LocalToday provides PinnedToday) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) {
                        InboxScreen(messages + ControlPanelFixtures.messages, context = context)
                    }
                }
            }
        }
        compose.withStatusBar()
        compose.onNodeWithText(newest.subject).assertIsDisplayed()
        compose.onNodeWithText(messages.last().subject).assertIsDisplayed()
        compose.onNodeWithText("482 913", substring = true).assertIsDisplayed()
        compose.screenshot("codes/group_${theme.name.lowercase()}")
        compose.onNodeWithText(newest.subject).performClick()
        compose.shown("Copy").assertIsDisplayed()
        compose.shown("2 messages").assertIsDisplayed()
    }
}
