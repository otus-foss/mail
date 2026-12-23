package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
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
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a reminder shows outside Write when it was not set: a toast. `ReadNoReplyTest` covers a mail that came back. */
@RunWith(RobolectricTestRunner::class)
class ReplyReminderSurfacesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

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
}
