package com.otusfoss.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.components.ReadNoReplyStrip
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a reminder shows outside Write: the strip on a mail that came back, and the toast when it was not set. */
@RunWith(RobolectricTestRunner::class)
class ReplyReminderSurfacesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun showStrip(theme: ThemeBase) {
        compose.show {
            OtusTheme(palette(theme)) {
                Box(Modifier.fillMaxSize().background(OtusColors.bgRegular).padding(PageTokens.pageInset)) {
                    ReadNoReplyStrip(LocalDate(2026, 10, 30), LocalDate(2026, 11, 6), Modifier.align(Alignment.Center))
                }
            }
        }
        compose.onNodeWithText("No reply yet").assertIsDisplayed()
        compose.onNodeWithText("Sent a week ago").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = STRIP)
    fun strip() {
        showStrip(ThemeBase.Otus)
        compose.screenshot("read/no_reply")
    }

    @Test
    @Config(qualifiers = STRIP)
    fun stripLight() {
        showStrip(ThemeBase.Light)
        compose.screenshot("read/no_reply_light")
    }

    @Test
    @Config(qualifiers = STRIP)
    fun stripBlack() {
        showStrip(ThemeBase.Black)
        compose.screenshot("read/no_reply_black")
    }

    @Test
    fun aReminderThatWasNotSetOffersRetryOverTheInbox() {
        val toasts = ToastState()
        toasts.show(ToastMessage("Sent, but couldn't set the reminder", UiAction("Retry") {}, sticky = true))
        compose.show {
            OtusTheme {
                // As in the app, the page's bar tells the toasts how far up they start.
                CompositionLocalProvider(LocalBottomClearance provides remember { BottomClearance() }) {
                    Box {
                        InboxScreen(
                            ReadViewFixtures.thread.take(2),
                            context = inboxContext {},
                            messageActions = ReadViewFixtures.actions(),
                        )
                        ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        compose.onNodeWithText("Retry").assertIsDisplayed()
        compose.screenshot("messages/reminder_not_set")
    }

    private companion object {
        /** Room for the strip alone, on the width of the drawn phone. */
        const val STRIP = "w412dp-h120dp-xxhdpi"
    }
}
